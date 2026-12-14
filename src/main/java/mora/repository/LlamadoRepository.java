package mora.repository;

import mora.entity.Llamado;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LlamadoRepository extends JpaRepository<Llamado, Long> {

    Optional<Llamado> findFirstByPedidoIdAndEstadoOrderByCreadoEnDesc(Long pedidoId, Llamado.Estado estado);

    Optional<Llamado> findFirstByPedidoIdOrderByCreadoEnDesc(Long pedidoId);

    // Todos los pendientes (para ADMIN y SUPERVISOR)
    List<Llamado> findByEstadoOrderByCreadoEnAsc(Llamado.Estado estado);

    // Pendientes de los pedidos de un mesero (el actual del pedido)
    @Query("SELECT l FROM Llamado l WHERE l.estado = :estado AND l.pedido.mesero.id = :meseroId ORDER BY l.creadoEn ASC")
    List<Llamado> pendientesDeMesero(@Param("estado") Llamado.Estado estado, @Param("meseroId") Long meseroId);
}