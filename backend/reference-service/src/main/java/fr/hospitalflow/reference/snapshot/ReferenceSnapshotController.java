package fr.hospitalflow.reference.snapshot;

import fr.hospitalflow.reference.dto.ReferenceSnapshotResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/internal/reference", produces = MediaType.APPLICATION_JSON_VALUE)
public class ReferenceSnapshotController {

    private final ReferenceSnapshotService snapshotService;

    public ReferenceSnapshotController(ReferenceSnapshotService snapshotService) {
        this.snapshotService = snapshotService;
    }

    @GetMapping("/snapshot")
    public ReferenceSnapshotResponse getSnapshot() {
        return snapshotService.getSnapshot();
    }
}
