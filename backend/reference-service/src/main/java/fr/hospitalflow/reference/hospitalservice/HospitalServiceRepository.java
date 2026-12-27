package fr.hospitalflow.reference.hospitalservice;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HospitalServiceRepository extends JpaRepository<HospitalServiceEntity, String> {

    List<HospitalServiceEntity> findAllByOrderByCodeAsc();
}
