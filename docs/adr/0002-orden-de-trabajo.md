# 0002. Orden de trabajo: backend primero y diseño en paralelo

- **Estado:** aceptada
- **Fecha:** 11 de diciembre de 2026

## Contexto

El documento v2.0 pone el diseño visual como etapa 1. Solo existe diseñada la pantalla de Inicio (estilo «Guarda»); faltan las otras seis, la versión móvil y el tema oscuro.

## Decisión

El backend y una rebanada vertical (una compra analizada de punta a punta) se construyen primero. Damián diseña el resto de pantallas por su cuenta mientras tanto. Cada pieza de diseño debe estar cerrada antes de la fase que la usa (véase [`../ROADMAP.md`](../ROADMAP.md)).

Si el mapa original (`docs/design/mapa-original.svg`) contradice el documento v2.0, manda el documento. Quedan descartados del mapa: inicio de sesión con Google, divisa y coste medio, y actualización diaria en la nube.

## Consecuencias

- La demo pública llega en la fase 5. (Se descartó el vídeo de la fase 1 que figuraba aquí.)
- Si una pantalla no está diseñada al llegar a la fase 3, el front empieza por las que sí lo están.
