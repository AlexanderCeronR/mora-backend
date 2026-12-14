package mora.controller;

import mora.dto.request.DetallePedidoRequest;
import mora.dto.response.ProductoResponse;
import mora.entity.*;
import mora.repository.*;
import mora.service.AsignacionService;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/publico")
@CrossOrigin(origins = "*")
public class PublicoController {

    private final ProductoRepository productoRepository;
    private final PedidoRepository pedidoRepository;
    private final MesaRepository mesaRepository;
    private final CalificacionRepository calificacionRepository;
    private final CalificacionOmitidaRepository omitidaRepository;
    private final LlamadoRepository llamadoRepository;
    private final AsignacionService asignacionService;

    public PublicoController(
            ProductoRepository productoRepository,
            PedidoRepository pedidoRepository,
            MesaRepository mesaRepository,
            CalificacionRepository calificacionRepository,
            CalificacionOmitidaRepository omitidaRepository,
            LlamadoRepository llamadoRepository,
            AsignacionService asignacionService) {
        this.productoRepository = productoRepository;
        this.pedidoRepository = pedidoRepository;
        this.mesaRepository = mesaRepository;
        this.calificacionRepository = calificacionRepository;
        this.omitidaRepository = omitidaRepository;
        this.llamadoRepository = llamadoRepository;
        this.asignacionService = asignacionService;
    }

    @GetMapping("/menu")
    public ResponseEntity<List<ProductoResponse>> verMenu() {
        List<ProductoResponse> productos = productoRepository
                .findByDisponibleTrue()
                .stream()
                .map(ProductoResponse::fromEntity)
                .toList();
        return ResponseEntity.ok(productos);
    }

    @GetMapping("/menu/{categoria}")
    public ResponseEntity<List<ProductoResponse>> verMenuPorCategoria(
            @PathVariable String categoria) {
        List<ProductoResponse> productos = productoRepository
                .findByCategoriaAndDisponibleTrue(categoria)
                .stream()
                .map(ProductoResponse::fromEntity)
                .toList();
        return ResponseEntity.ok(productos);
    }

    @PostMapping("/mesa/{mesaId}/pedido")
    @Transactional
    public ResponseEntity<Map<String, Object>> hacerPedido(
            @PathVariable Long mesaId,
            @RequestBody List<DetallePedidoRequest> detalles) {

        Mesa mesa = mesaRepository.findById(mesaId)
                .orElseThrow(() -> new RuntimeException(
                        "Mesa no encontrada"));

        if (detalles == null || detalles.isEmpty()) {
            throw new RuntimeException(
                    "El pedido debe tener al menos un producto");
        }

        Pedido pedido = Pedido.builder()
                .mesa(mesa)
                .mesero(null)
                .detalles(new ArrayList<>())
                .build();

        BigDecimal total = BigDecimal.ZERO;

        for (DetallePedidoRequest req : detalles) {
            if (req.getCantidad() == null || req.getCantidad() < 1) {
                throw new RuntimeException(
                        "La cantidad debe ser al menos 1");
            }

            Producto producto = productoRepository
                    .findById(req.getProductoId())
                    .orElseThrow(() -> new RuntimeException(
                            "Producto no encontrado"));

            if (!producto.getDisponible()) {
                throw new RuntimeException(
                        "Producto no disponible: " +
                                producto.getNombre());
            }

            BigDecimal subtotal = producto.getPrecio()
                    .multiply(BigDecimal.valueOf(req.getCantidad()));

            DetallePedido detalle = DetallePedido.builder()
                    .pedido(pedido)
                    .producto(producto)
                    .cantidad(req.getCantidad())
                    .subtotal(subtotal)
                    .notas(req.getNotas())
                    .build();

            pedido.getDetalles().add(detalle);
            total = total.add(subtotal);
        }

        pedido.setTotal(total);

        Optional<Usuario> meseroAsignado =
                asignacionService.asignarMeseroAutomatico(pedido);

        mesa.setEstado(Mesa.Estado.OCUPADA);
        mesaRepository.save(mesa);

        Pedido guardado = pedidoRepository.save(pedido);

        String mensajeAsignacion = meseroAsignado
                .map(m -> "Tu pedido fue asignado a " + m.getNombre())
                .orElse("Tu pedido fue recibido. " +
                        "Un mesero será asignado pronto.");

        Map<String, Object> resp = new HashMap<>();
        resp.put("pedidoId", guardado.getId());
        resp.put("tokenCliente", guardado.getTokenCliente());
        resp.put("total", guardado.getTotal());
        resp.put("meseroAsignado", meseroAsignado
                .map(Usuario::getNombre)
                .orElse("Pendiente"));
        resp.put("mensaje", mensajeAsignacion);

        return ResponseEntity.ok(resp);
    }

    @GetMapping("/pedido/{token}/estado")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> verEstadoPedido(
            @PathVariable String token) {

        Pedido pedido = pedidoRepository
                .findByTokenCliente(token)
                .orElseThrow(() -> new RuntimeException(
                        "Pedido no encontrado"));

        Map<String, Object> resp = new HashMap<>();
        resp.put("pedidoId", pedido.getId());
        resp.put("estado", pedido.getEstado().name());
        resp.put("estadoAsignacion",
                pedido.getEstadoAsignacion() != null
                        ? pedido.getEstadoAsignacion().name()
                        : "NUEVO");
        resp.put("mesero", pedido.getMesero() != null
                ? pedido.getMesero().getNombre()
                : "Pendiente de asignación");
        resp.put("total", pedido.getTotal());
        resp.put("calificado", calificacionRepository
                .findByPedidoId(pedido.getId()).isPresent());
        resp.put("calificacionOmitida", omitidaRepository
                .findByPedidoId(pedido.getId()).isPresent());
        resp.put("llamadoPendiente", llamadoRepository
                .findFirstByPedidoIdAndEstadoOrderByCreadoEnDesc(
                        pedido.getId(), Llamado.Estado.PENDIENTE)
                .isPresent());
        resp.put("puedeLlamar",
                pedido.getEstado() != Pedido.Estado.PAGADO
                        && pedido.getEstado() != Pedido.Estado.CANCELADO);
        resp.put("detalles", pedido.getDetalles().stream()
                .map(d -> {
                    Map<String, Object> det = new HashMap<>();
                    det.put("producto", d.getProducto().getNombre());
                    det.put("cantidad", d.getCantidad());
                    det.put("subtotal", d.getSubtotal());
                    return det;
                }).toList());

        return ResponseEntity.ok(resp);
    }

    @PostMapping("/pedido/{token}/llamar-mesero")
    @Transactional
    public ResponseEntity<Map<String, Object>> llamarMesero(
            @PathVariable String token,
            @RequestBody(required = false) Map<String, Object> body) {

        Pedido pedido = pedidoRepository.findByTokenCliente(token)
                .orElseThrow(() -> new RuntimeException(
                        "Pedido no encontrado"));

        if (pedido.getEstado() == Pedido.Estado.PAGADO
                || pedido.getEstado() == Pedido.Estado.CANCELADO) {
            throw new RuntimeException(
                    "Este pedido ya no admite llamados");
        }
        if (llamadoRepository
                .findFirstByPedidoIdAndEstadoOrderByCreadoEnDesc(
                        pedido.getId(), Llamado.Estado.PENDIENTE)
                .isPresent()) {
            throw new RuntimeException(
                    "Ya avisaste al mesero, enseguida te atienden");
        }

        Llamado.Motivo motivo = Llamado.Motivo.ASISTENCIA;
        if (body != null && body.get("motivo") != null) {
            try {
                motivo = Llamado.Motivo.valueOf(
                        body.get("motivo").toString());
            } catch (IllegalArgumentException ignorado) {
                // motivo inválido: se queda en ASISTENCIA
            }
        }

        Llamado llamado = new Llamado();
        llamado.setPedido(pedido);
        llamado.setMotivo(motivo);
        llamadoRepository.save(llamado);

        Map<String, Object> resp = new HashMap<>();
        resp.put("mensaje", pedido.getMesero() != null
                ? "Avisamos a " + pedido.getMesero().getNombre()
                : "Avisamos al equipo, enseguida te atienden");
        return ResponseEntity.ok(resp);
    }

    @PostMapping("/pedido/{token}/calificacion")
    @Transactional
    public ResponseEntity<Map<String, Object>> calificar(
            @PathVariable String token,
            @RequestBody Map<String, Object> body) {

        Pedido pedido = pedidoRepository.findByTokenCliente(token)
                .orElseThrow(() -> new RuntimeException(
                        "Pedido no encontrado"));

        if (pedido.getEstado() != Pedido.Estado.PAGADO) {
            throw new RuntimeException(
                    "Solo se puede calificar un pedido completado");
        }
        if (calificacionRepository.findByPedidoId(pedido.getId())
                .isPresent()) {
            throw new RuntimeException("Este pedido ya fue calificado");
        }

        Object p = body.get("puntuacion");
        int puntuacion = (p instanceof Number)
                ? ((Number) p).intValue() : 0;
        if (puntuacion < 1 || puntuacion > 5) {
            throw new RuntimeException("La puntuación debe ser de 1 a 5");
        }

        String comentario = body.get("comentario") != null
                ? body.get("comentario").toString().trim() : null;
        if (comentario != null && comentario.length() > 500) {
            comentario = comentario.substring(0, 500);
        }
        omitidaRepository.findByPedidoId(pedido.getId())
                .ifPresent(omitidaRepository::delete);
        calificacionRepository.save(Calificacion.builder()
                .pedido(pedido)
                .puntuacion(puntuacion)
                .comentario(comentario == null || comentario.isEmpty()
                        ? null : comentario)
                .estadoGestion(puntuacion <= 3
                        ? Calificacion.EstadoGestion.PENDIENTE
                        : Calificacion.EstadoGestion.NO_APLICA)
                .build());

        Map<String, Object> resp = new HashMap<>();
        resp.put("mensaje", "¡Gracias por tu opinión!");
        return ResponseEntity.ok(resp);
    }
    @PostMapping("/pedido/{token}/calificacion/omitir")
    @Transactional
    public ResponseEntity<Map<String, Object>> omitirCalificacion(
            @PathVariable String token) {

        Pedido pedido = pedidoRepository.findByTokenCliente(token)
                .orElseThrow(() -> new RuntimeException(
                        "Pedido no encontrado"));

        if (pedido.getEstado() != Pedido.Estado.PAGADO) {
            throw new RuntimeException(
                    "Solo se puede omitir en un pedido completado");
        }

        boolean yaCalificado = calificacionRepository
                .findByPedidoId(pedido.getId()).isPresent();
        boolean yaOmitido = omitidaRepository
                .findByPedidoId(pedido.getId()).isPresent();

        if (!yaCalificado && !yaOmitido) {
            CalificacionOmitida omitida = new CalificacionOmitida();
            omitida.setPedido(pedido);
            omitidaRepository.save(omitida);
        }

        Map<String, Object> resp = new HashMap<>();
        resp.put("mensaje", "Listo, gracias por tu visita");
        return ResponseEntity.ok(resp);
    }
}