package fr.hospitalflow.reference.hospitalservice;

import java.time.Instant;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "hospital_services", schema = "app")
@DynamicUpdate
public class HospitalServiceEntity {

    @Id
    @Column(name = "code", nullable = false, updatable = false, length = 20)
    private String code;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "physical_beds", nullable = false, updatable = false)
    private Integer physicalBeds;

    @Column(name = "active", nullable = false)
    private Boolean active;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected HospitalServiceEntity() {
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public Integer getPhysicalBeds() {
        return physicalBeds;
    }

    public Boolean getActive() {
        return active;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void rename(String name) {
        this.name = name;
    }

    public void markReferenceUpdated() {
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    private void updateTimestamp() {
        this.updatedAt = Instant.now();
    }
}
