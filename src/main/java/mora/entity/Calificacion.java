package mora.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "calificaciones")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Calificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "pedido_id", nullable = false, unique = true)
    private Pedido pedido;

    @Column(nullable = false)
    private Integer puntuacion;

    @Column(length = 500)
    private String comentario;

    @Column(nullable = false)
    private LocalDateTime fecha;

    // Seguimiento PQRS
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_gestion")
    @Builder.Default
    private EstadoGestion estadoGestion = EstadoGestion.NO_APLICA;

    @Column(name = "nota_interna", length = 500)
    private String notaInterna;

    @Column(name = "fecha_gestion")
    private LocalDateTime fechaGestion;

    @Column(name = "gestionado_por")
    private String gestionadoPor;

    @PrePersist
    public void prePersist() {
        this.fecha = LocalDateTime.now();
        if (this.estadoGestion == null) {
            this.estadoGestion = EstadoGestion.NO_APLICA;
        }
    }

    public enum EstadoGestion {
        NO_APLICA, PENDIENTE, EN_GESTION, RESUELTA
    }
}