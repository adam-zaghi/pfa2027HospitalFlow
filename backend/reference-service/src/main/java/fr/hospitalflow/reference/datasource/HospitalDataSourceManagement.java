package fr.hospitalflow.reference.datasource;

import fr.hospitalflow.reference.ReferenceMapper;
import fr.hospitalflow.reference.dto.HospitalDataSourceResponse;
import fr.hospitalflow.reference.dto.UpdateDataSourceActivationRequest;
import fr.hospitalflow.reference.exception.ActiveDataSourceConflictException;
import fr.hospitalflow.reference.exception.ReferenceResourceNotFoundException;
import fr.hospitalflow.reference.hospitalservice.HospitalServiceEntity;
import fr.hospitalflow.reference.hospitalservice.HospitalServiceManagement;
import fr.hospitalflow.reference.hospitalservice.HospitalServiceRepository;
import fr.hospitalflow.reference.messaging.HospitalDataSourceChangedPayload;
import fr.hospitalflow.reference.messaging.ReferenceOutboxService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HospitalDataSourceManagement {

    private final HospitalDataSourceRepository dataSourceRepository;
    private final HospitalServiceRepository hospitalServiceRepository;
    private final ReferenceMapper referenceMapper;
    private final ReferenceOutboxService outboxService;

    public HospitalDataSourceManagement(
            HospitalDataSourceRepository dataSourceRepository,
            HospitalServiceRepository hospitalServiceRepository,
            ReferenceMapper referenceMapper,
            ReferenceOutboxService outboxService) {
        this.dataSourceRepository = dataSourceRepository;
        this.hospitalServiceRepository = hospitalServiceRepository;
        this.referenceMapper = referenceMapper;
        this.outboxService = outboxService;
    }

    @Transactional(readOnly = true)
    public List<HospitalDataSourceResponse> list() {
        return dataSourceRepository.findAllByOrderBySourceCodeAsc()
                .stream()
                .map(referenceMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public HospitalDataSourceResponse getBySourceCode(String sourceCode) {
        return referenceMapper.toResponse(findBySourceCode(sourceCode));
    }

    @Transactional
    public HospitalDataSourceResponse setActive(
            String sourceCode,
            UpdateDataSourceActivationRequest request) {
        HospitalDataSourceEntity source = findBySourceCode(sourceCode);
        HospitalServiceEntity hospitalService = source.getHospitalService();
        HospitalServiceManagement.checkVersion(
                "Hospital service",
                hospitalService.getCode(),
                request.version(),
                hospitalService.getVersion());

        if (source.getActive().equals(request.active())) {
            return referenceMapper.toResponse(source);
        }

        if (request.active()) {
            dataSourceRepository.findFirstByHospitalService_CodeAndActiveTrue(hospitalService.getCode())
                    .filter(activeSource -> !activeSource.getId().equals(source.getId()))
                    .ifPresent(activeSource -> {
                        throw new ActiveDataSourceConflictException(
                                hospitalService.getCode(),
                                activeSource.getSourceCode());
                    });
        }

        source.setActive(request.active());
        hospitalService.markReferenceUpdated();
        dataSourceRepository.saveAndFlush(source);
        hospitalServiceRepository.saveAndFlush(hospitalService);

        String eventType = request.active() ? "DATA_SOURCE_ACTIVATED" : "DATA_SOURCE_DEACTIVATED";
        outboxService.enqueue(
                eventType,
                hospitalService.getCode(),
                source.getSourceCode(),
                hospitalService.getVersion(),
                new HospitalDataSourceChangedPayload(
                        source.getId(),
                        source.getSourceCode(),
                        hospitalService.getCode(),
                        source.getActive()));
        return referenceMapper.toResponse(source);
    }

    private HospitalDataSourceEntity findBySourceCode(String sourceCode) {
        return dataSourceRepository.findBySourceCode(sourceCode)
                .orElseThrow(() -> new ReferenceResourceNotFoundException("Hospital data source", sourceCode));
    }
}
