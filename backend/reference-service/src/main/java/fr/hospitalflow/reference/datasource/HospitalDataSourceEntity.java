package fr.hospitalflow.reference.datasource;

import fr.hospitalflow.reference.hospitalservice.HospitalServiceEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hospital_data_sources", schema = "app")
public class HospitalDataSourceEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "source_code", nullable = false, unique = true, updatable = false, length = 80)
    private String sourceCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hospital_service_code", nullable = false, updatable = false)
    private HospitalServiceEntity hospitalService;

    @Column(name = "active", nullable = false)
    private Boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected HospitalDataSourceEntity() {
    }

    public UUID getId() {
        return id;
    }

    public String getSourceCode() {
        return sourceCode;
    }

    public HospitalServiceEntity getHospitalService() {
        return hospitalService;
    }

    public Boolean getActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }

    @PreUpdate
    private void updateTimestamp() {
        this.updatedAt = Instant.now();
    }
}
