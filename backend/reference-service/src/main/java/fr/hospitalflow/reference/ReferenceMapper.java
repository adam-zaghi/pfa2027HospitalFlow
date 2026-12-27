package fr.hospitalflow.reference;

import fr.hospitalflow.reference.datasource.HospitalDataSourceEntity;
import fr.hospitalflow.reference.dto.HospitalDataSourceResponse;
import fr.hospitalflow.reference.dto.HospitalServiceResponse;
import fr.hospitalflow.reference.hospitalservice.HospitalServiceEntity;
import org.springframework.stereotype.Component;

@Component
public class ReferenceMapper {

    public HospitalServiceResponse toResponse(HospitalServiceEntity entity) {
        return new HospitalServiceResponse(
                entity.getCode(),
                entity.getName(),
                entity.getPhysicalBeds(),
                entity.getActive(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    public HospitalDataSourceResponse toResponse(HospitalDataSourceEntity entity) {
        return new HospitalDataSourceResponse(
                entity.getId(),
                entity.getSourceCode(),
                entity.getHospitalService().getCode(),
                entity.getActive(),
                entity.getHospitalService().getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
