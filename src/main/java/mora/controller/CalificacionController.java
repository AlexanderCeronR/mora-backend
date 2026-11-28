package mora.controller;

import mora.entity.Calificacion;
import mora.entity.Pedido;
import mora.entity.Usuario;
import mora.repository.CalificacionRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.*;

@RestController
@RequestMapping("/calificaciones")
@CrossOrigin(origins = "*")
public class CalificacionController {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    private final CalificacionRepository calificacionRepository;

    public CalificacionController(
            CalificacionRepository calificacionRepository) {
        this.calificacionRepository = calificacionRepository;
    }

    // ---------- Utilidades ----------

    // La fecha se guarda con la hora del servidor (normalmente UTC).
    // Se convierte a hora de Bogotá para agrupar por día y franja.
    private ZonedDateTime aBogota(LocalDateTime f) {
        return f.atZone(ZoneOffset.UTC).withZoneSameInstant(BOGOTA);
    }

    private String franja(int hora) {
        if (hora < 11) return "MANANA";      // antes de 11:00
        if (hora < 15) return "ALMUERZO";    // 11:00 a 14:59
        if (hora < 19) return "TARDE";       // 15:00 a 18:59
        return "NOCHE";                      // 19:00 en adelante
    }

    private Map<String, Object> aMapa(Calificacion c) {
        Pedido p = c.getPedido();
        Usuario m = p.getMesero();

        Map<String, Object> f = new HashMap<>();
        f.put("id", c.getId());
        f.put("pedidoId", p.getId());
        f.put("mesa", p.getMesa() != null ? p.getMesa().getNumero() : null);
        f.put("meseroId", m != null ? m.getId() : null);
        f.put("mesero", m != null ? m.getNombre() : "Sin asignar");
        f.put("puntuacion", c.getPuntuacion());
        f.put("comentario", c.getComentario());
        f.put("fecha", aBogota(c.getFecha()).toLocalDateTime().toString());
        f.put("estadoGestion", c.getEstadoGestion().name());
        f.put("notaInterna", c.getNotaInterna());
        f.put("fechaGestion", c.getFechaGestion() != null
                ? aBogota(c.getFechaGestion()).toLocalDateTime().toString()
                : null);
        f.put("gestionadoPor", c.getGestionadoPor());
        return f;
    }

    // ---------- Listado ----------

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @Transactional(readOnly = true)
    public ResponseEntity<List<Map<String, Object>>> listar(
            @RequestParam(required = false) LocalDate desde,
            @RequestParam(required = false) LocalDate hasta,
            @RequestParam(required = false) Integer puntuacion,
            @RequestParam(required = false) Long meseroId,
            @RequestParam(required = false) String estado) {

        LocalDateTime ini = desde != null
                ? desde.atStartOfDay(BOGOTA)
                  .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
                : LocalDateTime.of(2000, 1, 1, 0, 0);
        LocalDateTime fin = hasta != null
                ? hasta.plusDays(1).atStartOfDay(BOGOTA)
                  .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
                : LocalDateTime.of(2100, 1, 1, 0, 0);

        List<Map<String, Object>> resultado = new ArrayList<>();

        for (Calificacion c : calificacionRepository
                .findEntreFechas(ini, fin)) {

            if (puntuacion != null
                    && !puntuacion.equals(c.getPuntuacion())) continue;

            if (meseroId != null) {
                Usuario m = c.getPedido().getMesero();
                if (m == null || !meseroId.equals(m.getId())) continue;
            }

            if (estado != null && !estado.isBlank()
                    && !c.getEstadoGestion().name().equals(estado)) continue;

            resultado.add(aMapa(c));
        }

        return ResponseEntity.ok(resultado);
    }

    // ---------- Resumen y mapas de calor ----------

    @GetMapping("/resumen")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> resumen() {

        List<Calificacion> todas = calificacionRepository.findAll();
        int total = todas.size();

        double suma = 0;
        int[] distribucion = new int[6]; // posiciones 1 a 5
        int satisfechos = 0;
        int insatisfechos = 0;

        // día (1=lunes ... 7=domingo) -> franja -> [suma, conteo]
        Map<Integer, Map<String, double[]>> calorDia = new TreeMap<>();
        // mesero -> día -> [suma, conteo]
        Map<String, Map<Integer, double[]>> calorMesero = new TreeMap<>();

        for (Calificacion c : todas) {
            int p = c.getPuntuacion();
            suma += p;
            distribucion[p]++;
            if (p >= 4) satisfechos++;
            if (p <= 2) insatisfechos++;

            ZonedDateTime z = aBogota(c.getFecha());
            int dia = z.getDayOfWeek().getValue();
            String fr = franja(z.getHour());

            calorDia.computeIfAbsent(dia, k -> new HashMap<>())
                    .computeIfAbsent(fr, k -> new double[2]);
            calorDia.get(dia).get(fr)[0] += p;
            calorDia.get(dia).get(fr)[1] += 1;

            Usuario m = c.getPedido().getMesero();
            String nombre = m != null ? m.getNombre() : "Sin asignar";
            calorMesero.computeIfAbsent(nombre, k -> new HashMap<>())
                    .computeIfAbsent(dia, k -> new double[2]);
            calorMesero.get(nombre).get(dia)[0] += p;
            calorMesero.get(nombre).get(dia)[1] += 1;
        }

        // Mapa de calor día x franja como lista de celdas
        List<Map<String, Object>> celdasDia = new ArrayList<>();
        for (int dia = 1; dia <= 7; dia++) {
            for (String fr : List.of("MANANA", "ALMUERZO", "TARDE", "NOCHE")) {
                double[] v = calorDia.getOrDefault(dia, Map.of()).get(fr);
                Map<String, Object> celda = new HashMap<>();
                celda.put("dia", dia);
                celda.put("franja", fr);
                celda.put("conteo", v == null ? 0 : (int) v[1]);
                celda.put("promedio", v == null ? null
                        : Math.round(v[0] / v[1] * 100.0) / 100.0);
                celdasDia.add(celda);
            }
        }

        // Mapa de calor mesero x día
        List<Map<String, Object>> celdasMesero = new ArrayList<>();
        calorMesero.forEach((nombre, dias) -> {
            for (int dia = 1; dia <= 7; dia++) {
                double[] v = dias.get(dia);
                Map<String, Object> celda = new HashMap<>();
                celda.put("mesero", nombre);
                celda.put("dia", dia);
                celda.put("conteo", v == null ? 0 : (int) v[1]);
                celda.put("promedio", v == null ? null
                        : Math.round(v[0] / v[1] * 100.0) / 100.0);
                celdasMesero.add(celda);
            }
        });

        Map<String, Object> dist = new LinkedHashMap<>();
        for (int i = 1; i <= 5; i++) dist.put(String.valueOf(i), distribucion[i]);

        Map<String, Object> resp = new HashMap<>();
        resp.put("total", total);
        resp.put("promedio", total == 0 ? 0
                : Math.round(suma / total * 100.0) / 100.0);
        resp.put("porcentajeSatisfechos", total == 0 ? 0
                : Math.round(satisfechos * 1000.0 / total) / 10.0);
        resp.put("porcentajeInsatisfechos", total == 0 ? 0
                : Math.round(insatisfechos * 1000.0 / total) / 10.0);
        resp.put("pendientes", calificacionRepository
                .countByEstadoGestion(Calificacion.EstadoGestion.PENDIENTE));
        resp.put("enGestion", calificacionRepository
                .countByEstadoGestion(Calificacion.EstadoGestion.EN_GESTION));
        resp.put("distribucion", dist);
        resp.put("mapaCalorDia", celdasDia);
        resp.put("mapaCalorMesero", celdasMesero);

        return ResponseEntity.ok(resp);
    }

    // ---------- Gestión PQRS ----------

    @PatchMapping("/{id}/gestion")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @Transactional
    public ResponseEntity<Map<String, Object>> gestionar(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication auth) {

        Calificacion c = calificacionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException(
                        "Calificación no encontrada"));

        Calificacion.EstadoGestion nuevo;
        try {
            nuevo = Calificacion.EstadoGestion.valueOf(body.get("estado"));
        } catch (Exception e) {
            throw new RuntimeException("Estado de gestión inválido");
        }

        String nota = body.get("nota");
        if (nota != null) {
            nota = nota.trim();
            if (nota.length() > 500) nota = nota.substring(0, 500);
        }

        c.setEstadoGestion(nuevo);
        c.setNotaInterna(nota == null || nota.isEmpty() ? null : nota);
        c.setFechaGestion(LocalDateTime.now());
        c.setGestionadoPor(auth != null ? auth.getName() : null);
        calificacionRepository.save(c);

        return ResponseEntity.ok(aMapa(c));
    }
}