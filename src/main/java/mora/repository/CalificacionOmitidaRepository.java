package mora.repository;

import mora.entity.CalificacionOmitida;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface CalificacionOmitidaRepository
        extends JpaRepository<CalificacionOmitida, Long> {

    Optional<CalificacionOmitida> findByPedidoId(Long pedidoId);

    long countByCreadoEnBetween(LocalDateTime desde, LocalDateTime hasta);
}