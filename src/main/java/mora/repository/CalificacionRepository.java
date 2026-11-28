package mora.repository;

import mora.entity.Calificacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface CalificacionRepository
        extends JpaRepository<Calificacion, Long> {

    Optional<Calificacion> findByPedidoId(Long pedidoId);

    @Query("SELECT c FROM Calificacion c " +
            "WHERE c.fecha >= :desde AND c.fecha <= :hasta " +
            "ORDER BY c.fecha DESC")
    List<Calificacion> findEntreFechas(LocalDateTime desde,
                                       LocalDateTime hasta);

    long countByEstadoGestion(Calificacion.EstadoGestion estado);
}