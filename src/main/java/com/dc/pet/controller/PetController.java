package com.dc.pet.controller;

import com.dc.pet.dto.PetRequest;
import com.dc.pet.dto.PetResponse;
import com.dc.pet.service.PetService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/**
 * API REST de mascotas.
 */
@RestController
@RequestMapping("/api/v1/pets")
@RequiredArgsConstructor
public class PetController {

    private final PetService petService;

    /**
     * Lista las mascotas ordenadas por id. Filtros opcionales y combinables:
     * {@code speciesId}, {@code breedId} y {@code name} (parcial, sin distinguir mayúsculas ni acentos).
     */
    @GetMapping
    public PagedModel<PetResponse> list(@RequestParam(required = false) Long speciesId,
                                        @RequestParam(required = false) Long breedId,
                                        @RequestParam(required = false) String name,
                                        @SortDefault("id") Pageable pageable) {
        return new PagedModel<>(petService.findAll(speciesId, breedId, name, pageable));
    }

    @GetMapping("/{id}")
    public PetResponse get(@PathVariable Long id) {
        return petService.findById(id);
    }

    @PostMapping
    public ResponseEntity<PetResponse> create(@Valid @RequestBody PetRequest request) {
        PetResponse created = petService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    public PetResponse update(@PathVariable Long id, @Valid @RequestBody PetRequest request) {
        return petService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        petService.delete(id);
    }
}
