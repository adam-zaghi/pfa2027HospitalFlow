package fr.hospitalflow.reference.datasource;

import fr.hospitalflow.reference.dto.HospitalDataSourceResponse;
import fr.hospitalflow.reference.dto.UpdateDataSourceActivationRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/reference/sources", produces = MediaType.APPLICATION_JSON_VALUE)
public class HospitalDataSourceController {

    private final HospitalDataSourceManagement dataSourceManagement;

    public HospitalDataSourceController(HospitalDataSourceManagement dataSourceManagement) {
        this.dataSourceManagement = dataSourceManagement;
    }

    @GetMapping
    public List<HospitalDataSourceResponse> list() {
        return dataSourceManagement.list();
    }

    @GetMapping("/{sourceCode}")
    public HospitalDataSourceResponse getBySourceCode(@PathVariable String sourceCode) {
        return dataSourceManagement.getBySourceCode(sourceCode);
    }

    @PatchMapping(path = "/{sourceCode}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public HospitalDataSourceResponse setActive(
            @PathVariable String sourceCode,
            @Valid @RequestBody UpdateDataSourceActivationRequest request) {
        return dataSourceManagement.setActive(sourceCode, request);
    }
}
