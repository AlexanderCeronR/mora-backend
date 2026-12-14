package mora.controller;

import mora.entity.Llamado;
import mora.repository.LlamadoRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/llamados")
public class LlamadoController {

    private final LlamadoRepository llamadoRepository;

    public LlamadoController(LlamadoRepository llamadoRepository) {
        this.llamadoRepository = llamadoRepository;
    }

    @GetMapping("/pendientes")
    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('ADMIN','SUPERVISOR','MESERO')")
    public ResponseEntity<List<Map<String, Object>>> pendientes() {
        List<Map<String, Object>> lista = llamadoRepository
                .findByEstadoOrderByCreadoEnAsc(Llamado.Estado.PENDIENTE)
                .stream()
                .map(l -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("id", l.getId());
                    m.put("pedidoId", l.getPedido().getId());
                    m.put("mesa", l.getPedido().getMesa().getNumero());
                    m.put("motivo", l.getMotivo().name());
                    m.put("creadoEn", l.getCreadoEn().toString());
                    m.put("meseroId", l.getPedido().getMesero() != null
                            ? l.getPedido().getMesero().getId() : null);
                    m.put("mesero", l.getPedido().getMesero() != null
                            ? l.getPedido().getMesero().getNombre() : null);
                    return m;
                }).toList();
        return ResponseEntity.ok(lista);
    }

    @PatchMapping("/{id}/atender")
    @Transactional
    @PreAuthorize("hasAnyRole('ADMIN','SUPERVISOR','MESERO')")
    public ResponseEntity<Map<String, Object>> atender(
            @PathVariable Long id) {
        Llamado llamado = llamadoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException(
                        "Llamado no encontrado"));
        llamado.setEstado(Llamado.Estado.ATENDIDO);
        llamado.setAtendidoEn(LocalDateTime.now());
        llamadoRepository.save(llamado);

        Map<String, Object> resp = new HashMap<>();
        resp.put("mensaje", "Llamado atendido");
        return ResponseEntity.ok(resp);
    }
}