# Spec Delta

## MODIFIED Requirements

### Requirement: Posicionamiento continuo y sub-grid snap opcional
The system SHALL default to continuous free placement on the targeted surface face—preserving the actual raycast surface coordinate along the face normal for both full and partial-height/partial-width blocks—and SHALL support an optional configurable sub-grid snap mode per player.

#### Scenario: Colocación en modo libre continuo
- **WHEN** el jugador tiene activo el modo libre y coloca un item sobre la cara de un bloque
- **THEN** la posición almacenada del item coincide con las coordenadas continuas del punto de impacto proyectado sobre esa cara más el desplazamiento normal configurado

#### Scenario: Colocación con sub-grid snap activo
- **WHEN** el jugador activa el modo sub-grid snap (por ejemplo con granularidad `1/16` o `1/8` de bloque) y coloca un item
- **THEN** las coordenadas tangentes a la cara del bloque se redondean al punto de sub-grilla más cercano manteniendo la coordenada normal apoyada sobre la superficie real impactada

#### Scenario: Colocación sobre bloques no completos (losas, placas, escotillas, alfombras y caras parciales)
- **WHEN** un jugador coloca un item sobre una superficie cuya posición normal no coincide con el borde exterior `0.0` o `1.0` del cubo de bloque (como una losa inferior a `+0.5`, una escotilla cerrada abajo a `+0.1875`, una placa de presión o alfombra a `+0.0625`, o una cara lateral/inferior retraída)
- **THEN** la coordenada normal almacenada del item se calcula a partir del punto de impacto real del raycast dentro del bloque de soporte más `normalOffset` en la dirección normal de la cara, evitando que el item flote a la altura de un bloque completo tanto en modo libre como en modo `SNAP`
