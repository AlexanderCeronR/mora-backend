package mora.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "llamados")
@Getter
@Setter
public class Llamado {

    public enum Motivo { ASISTENCIA, CUENTA, AGUA_SERVILLETAS, OTRO }
    public enum Estado { PENDIENTE, ATENDIDO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id")
    private Pedido pedido;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Motivo motivo = Motivo.ASISTENCIA;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Estado estado = Estado.PENDIENTE;

    @Column(nullable = false)
    private LocalDateTime creadoEn;

    private LocalDateTime atendidoEn;

    @PrePersist
    void antesDeGuardar() {
        if (creadoEn == null) creadoEn = LocalDateTime.now();
    }
}