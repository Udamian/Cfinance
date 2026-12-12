package com.cfinance.backend.instrumentos;

import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InstrumentService {

    private final InstrumentRepository instruments;
    private final ListingRepository listings;
    private final Clock clock;

    InstrumentService(InstrumentRepository instruments, ListingRepository listings, Clock clock) {
        this.instruments = instruments;
        this.listings = listings;
        this.clock = clock;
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
}
