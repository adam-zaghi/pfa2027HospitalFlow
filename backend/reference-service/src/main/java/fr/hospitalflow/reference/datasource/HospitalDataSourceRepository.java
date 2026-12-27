package fr.hospitalflow.reference.datasource;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HospitalDataSourceRepository extends JpaRepository<HospitalDataSourceEntity, UUID> {

    List<HospitalDataSourceEntity> findAllByOrderBySourceCodeAsc();

    Optional<HospitalDataSourceEntity> findBySourceCode(String sourceCode);

    Optional<HospitalDataSourceEntity> findFirstByHospitalService_CodeAndActiveTrue(String serviceCode);
}
