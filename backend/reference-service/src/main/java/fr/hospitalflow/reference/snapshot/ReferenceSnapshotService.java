package fr.hospitalflow.reference.snapshot;

import fr.hospitalflow.reference.ReferenceMapper;
import fr.hospitalflow.reference.datasource.HospitalDataSourceRepository;
import fr.hospitalflow.reference.dto.ReferenceSnapshotResponse;
import fr.hospitalflow.reference.hospitalservice.HospitalServiceRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReferenceSnapshotService {

    private final HospitalServiceRepository hospitalServiceRepository;
    private final HospitalDataSourceRepository dataSourceRepository;
    private final ReferenceMapper referenceMapper;

    public ReferenceSnapshotService(
            HospitalServiceRepository hospitalServiceRepository,
            HospitalDataSourceRepository dataSourceRepository,
            ReferenceMapper referenceMapper) {
        this.hospitalServiceRepository = hospitalServiceRepository;
        this.dataSourceRepository = dataSourceRepository;
        this.referenceMapper = referenceMapper;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReferenceSnapshotResponse getSnapshot() {
        return new ReferenceSnapshotResponse(
                Instant.now(),
                hospitalServiceRepository.findAllByOrderByCodeAsc()
                        .stream()
                        .map(referenceMapper::toResponse)
                        .toList(),
                dataSourceRepository.findAllByOrderBySourceCodeAsc()
                        .stream()
                        .map(referenceMapper::toResponse)
                        .toList());
    }
}
