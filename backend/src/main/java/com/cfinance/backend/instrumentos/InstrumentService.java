package com.cfinance.backend.instrumentos;

import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InstrumentService {

    private final InstrumentRepository instruments;
    private final ListingRepository listings;
    private final Clock clock;
    private final JdbcTemplate jdbc;

    InstrumentService(InstrumentRepository instruments, ListingRepository listings, Clock clock, JdbcTemplate jdbc) {
        this.instruments = instruments;
        this.listings = listings;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    /**
     * Da de alta un instrumento con sus listados. Las reglas de negocio dan un 422 y los choques con lo
     * ya registrado, un 409. No descarga precios: eso lo hace el recolector (se lanza aparte).
     */
    @Transactional
    public InstrumentView register(InstrumentRequest request) {
        InstrumentValidation validation = InstrumentValidator.validate(request, LocalDate.now(clock));
        if (!validation.valid()) {
            throw RequestRejectedException.unprocessable(validation.errors());
        }
        InstrumentDraft draft = validation.draft();

        List<ValidationIssue> conflicts = new ArrayList<>();
        if (instruments.existsById(draft.isin())) {
            conflicts.add(new ValidationIssue("ISIN_DUPLICADO", "isin",
                    "El instrumento " + draft.isin() + " ya está dado de alta."));
        }
        if (listings.existsBySymbol(draft.reference().symbol())) {
            conflicts.add(new ValidationIssue("SIMBOLO_REFERENCIA_DUPLICADO", "referenceSymbol",
                    "El símbolo " + draft.reference().symbol() + " ya pertenece a otro instrumento."));
        }
        draft.backup().ifPresent(backup -> {
            if (listings.existsBySymbol(backup.symbol())) {
                conflicts.add(new ValidationIssue("SIMBOLO_RESPALDO_DUPLICADO", "backupSymbol",
                        "El símbolo " + backup.symbol() + " ya pertenece a otro instrumento."));
            }
        });
        if (!conflicts.isEmpty()) {
            throw RequestRejectedException.conflict(conflicts);
        }

        // Se vuelca el instrumento antes de insertar sus listados, que lo referencian (clave foránea).
        InstrumentEntity instrument = instruments.saveAndFlush(
                new InstrumentEntity(draft.isin(), draft.name(), true, draft.launchDate(), false));
        List<ListingEntity> saved = new ArrayList<>();
        saved.add(listings.save(new ListingEntity(
                draft.isin(), ListingEntity.ROLE_REFERENCE, draft.reference().market(), draft.reference().symbol())));
        draft.backup().ifPresent(backup -> saved.add(listings.save(new ListingEntity(
                draft.isin(), ListingEntity.ROLE_BACKUP, backup.market(), backup.symbol()))));
        return InstrumentView.of(instrument, saved);
    }

    @Transactional(readOnly = true)
    public List<InstrumentView> list() {
        List<InstrumentEntity> all = instruments.findAll();
        Map<String, List<ListingEntity>> byIsin = listings.findByIsinIn(
                        all.stream().map(InstrumentEntity::getIsin).toList())
                .stream().collect(Collectors.groupingBy(ListingEntity::getIsin));
        return all.stream()
                .sorted(Comparator.comparing(InstrumentEntity::getName))
                .map(i -> InstrumentView.of(i, byIsin.getOrDefault(i.getIsin(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<InstrumentView> find(String isin) {
        return instruments.findById(isin)
                .map(i -> InstrumentView.of(i, listings.findByIsinIn(List.of(isin))));
    }

    /**
     * Edita el nombre, la fecha de lanzamiento y los símbolos de un instrumento. El ISIN no cambia. Un
     * símbolo con precios guardados no se puede cambiar ni quitar (los precios quedarían bajo otro valor):
     * da un 409. Dar de alta un respaldo que no había sí se puede hacer siempre.
     *
     * @return vacío si el instrumento no existe
     */
    @Transactional
    public Optional<InstrumentView> update(String isin, InstrumentRequest request) {
        Optional<InstrumentEntity> found = instruments.findById(isin);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        if (request.isin() != null && !request.isin().isBlank() && !request.isin().strip().toUpperCase(Locale.ROOT).equals(isin)) {
            throw RequestRejectedException.unprocessable(List.of(new ValidationIssue("ISIN_NO_CAMBIABLE", "isin",
                    "El ISIN no se puede cambiar; da de alta otro instrumento.")));
        }
        InstrumentValidation validation = InstrumentValidator.validate(new InstrumentRequest(isin, request.name(),
                request.accumulating(), request.launchDate(), request.referenceSymbol(), request.backupSymbol()),
                LocalDate.now(clock));
        if (!validation.valid()) {
            throw RequestRejectedException.unprocessable(validation.errors());
        }
        InstrumentDraft draft = validation.draft();

        Map<String, ListingEntity> current = listings.findByIsinIn(List.of(isin)).stream()
                .collect(Collectors.toMap(ListingEntity::getRole, l -> l));
        List<ValidationIssue> conflicts = new ArrayList<>();
        ListingEntity reference = current.get(ListingEntity.ROLE_REFERENCE);
        changeSymbol(reference, draft.reference(), "referenceSymbol", "SIMBOLO_REFERENCIA_DUPLICADO", conflicts);
        ListingEntity backup = current.get(ListingEntity.ROLE_BACKUP);
        if (draft.backup().isPresent()) {
            if (backup == null) {
                if (listings.existsBySymbol(draft.backup().get().symbol())) {
                    conflicts.add(new ValidationIssue("SIMBOLO_RESPALDO_DUPLICADO", "backupSymbol",
                            "El símbolo " + draft.backup().get().symbol() + " ya pertenece a otro instrumento."));
                }
            } else {
                changeSymbol(backup, draft.backup().get(), "backupSymbol", "SIMBOLO_RESPALDO_DUPLICADO", conflicts);
            }
        } else if (backup != null && hasPrices(backup)) {
            conflicts.add(new ValidationIssue("SIMBOLO_CON_PRECIOS", "backupSymbol",
                    "El respaldo " + backup.getSymbol() + " tiene precios guardados y no se puede quitar."));
        }
        if (!conflicts.isEmpty()) {
            throw RequestRejectedException.conflict(conflicts);
        }

        InstrumentEntity instrument = found.get();
        instrument.update(draft.name(), draft.launchDate());
        instruments.saveAndFlush(instrument);
        if (reference != null) {
            applySymbol(reference, draft.reference());
        }
        if (draft.backup().isPresent()) {
            if (backup == null) {
                listings.save(new ListingEntity(isin, ListingEntity.ROLE_BACKUP,
                        draft.backup().get().market(), draft.backup().get().symbol()));
            } else {
                applySymbol(backup, draft.backup().get());
            }
        } else if (backup != null) {
            listings.delete(backup);
        }
        listings.flush();
        return Optional.of(InstrumentView.of(instrument, listings.findByIsinIn(List.of(isin))));
    }

    /** Anota un conflicto si el símbolo cambia y está ocupado o ya tiene precios. */
    private void changeSymbol(
            ListingEntity listing, InstrumentDraft.Listing wanted, String field, String duplicateCode, List<ValidationIssue> conflicts) {
        if (listing == null || listing.getSymbol().equals(wanted.symbol())) {
            return;
        }
        if (hasPrices(listing)) {
            conflicts.add(new ValidationIssue("SIMBOLO_CON_PRECIOS", field, "El símbolo " + listing.getSymbol()
                    + " tiene precios guardados y no se puede cambiar por " + wanted.symbol() + "."));
        } else if (listings.existsBySymbol(wanted.symbol())) {
            conflicts.add(new ValidationIssue(duplicateCode, field,
                    "El símbolo " + wanted.symbol() + " ya pertenece a otro instrumento."));
        }
    }

    private static void applySymbol(ListingEntity listing, InstrumentDraft.Listing wanted) {
        if (!listing.getSymbol().equals(wanted.symbol())) {
            listing.changeSymbol(wanted.market(), wanted.symbol());
        }
    }

    private boolean hasPrices(ListingEntity listing) {
        Long count = jdbc.queryForObject("select count(*) from precio_diario where cotizacion_id = ?", Long.class, listing.getId());
        return count != null && count > 0;
    }
}
