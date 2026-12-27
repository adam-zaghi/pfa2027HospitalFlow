package fr.hospitalflow.reference.hospitalservice;

import fr.hospitalflow.reference.dto.HospitalServiceResponse;
import fr.hospitalflow.reference.dto.UpdateHospitalServiceRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/reference/services", produces = MediaType.APPLICATION_JSON_VALUE)
public class HospitalServiceController {

    private final HospitalServiceManagement hospitalServiceManagement;

    public HospitalServiceController(HospitalServiceManagement hospitalServiceManagement) {
        this.hospitalServiceManagement = hospitalServiceManagement;
    }

    @GetMapping
    public List<HospitalServiceResponse> list() {
        return hospitalServiceManagement.list();
    }

    @GetMapping("/{code}")
    public HospitalServiceResponse getByCode(@PathVariable String code) {
        return hospitalServiceManagement.getByCode(code);
    }

    @PutMapping(path = "/{code}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public HospitalServiceResponse updateName(
            @PathVariable String code,
            @Valid @RequestBody UpdateHospitalServiceRequest request) {
        return hospitalServiceManagement.updateName(code, request);
    }
}
