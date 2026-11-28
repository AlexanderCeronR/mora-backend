package mora.repository;

import mora.entity.Calificacion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CalificacionRepository
        extends JpaRepository<Calificacion, Long> {
    Optional<Calificacion> findByPedidoId(Long pedidoId);
}