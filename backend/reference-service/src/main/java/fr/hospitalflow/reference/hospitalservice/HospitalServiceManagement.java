package fr.hospitalflow.reference.hospitalservice;

import fr.hospitalflow.reference.ReferenceMapper;
import fr.hospitalflow.reference.dto.HospitalServiceResponse;
import fr.hospitalflow.reference.dto.UpdateHospitalServiceRequest;
import fr.hospitalflow.reference.exception.ReferenceResourceNotFoundException;
import fr.hospitalflow.reference.exception.ReferenceVersionConflictException;
import fr.hospitalflow.reference.messaging.HospitalServiceChangedPayload;
import fr.hospitalflow.reference.messaging.ReferenceOutboxService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HospitalServiceManagement {

    private final HospitalServiceRepository hospitalServiceRepository;
    private final ReferenceMapper referenceMapper;
    private final ReferenceOutboxService outboxService;

    public HospitalServiceManagement(
            HospitalServiceRepository hospitalServiceRepository,
            ReferenceMapper referenceMapper,
            ReferenceOutboxService outboxService) {
        this.hospitalServiceRepository = hospitalServiceRepository;
        this.referenceMapper = referenceMapper;
        this.outboxService = outboxService;
    }

    @Transactional(readOnly = true)
    public List<HospitalServiceResponse> list() {
        return hospitalServiceRepository.findAllByOrderByCodeAsc()
                .stream()
                .map(referenceMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public HospitalServiceResponse getByCode(String code) {
        return referenceMapper.toResponse(findByCode(code));
    }

    @Transactional
    public HospitalServiceResponse updateName(String code, UpdateHospitalServiceRequest request) {
        HospitalServiceEntity hospitalService = findByCode(code);
        checkVersion("Hospital service", code, request.version(), hospitalService.getVersion());
        if (hospitalService.getName().equals(request.name())) {
            return referenceMapper.toResponse(hospitalService);
        }

        hospitalService.rename(request.name());
        hospitalServiceRepository.saveAndFlush(hospitalService);
        outboxService.enqueue(
                "HOSPITAL_SERVICE_UPDATED",
                hospitalService.getCode(),
                null,
                hospitalService.getVersion(),
                new HospitalServiceChangedPayload(
                        hospitalService.getName(),
                        hospitalService.getPhysicalBeds(),
                        hospitalService.getActive()));
        return referenceMapper.toResponse(hospitalService);
    }

    private HospitalServiceEntity findByCode(String code) {
        return hospitalServiceRepository.findById(code)
                .orElseThrow(() -> new ReferenceResourceNotFoundException("Hospital service", code));
    }

    public static void checkVersion(String resourceType, String identifier, Long expected, Long actual) {
        if (!actual.equals(expected)) {
            throw new ReferenceVersionConflictException(resourceType, identifier, expected, actual);
        }
    }
}
