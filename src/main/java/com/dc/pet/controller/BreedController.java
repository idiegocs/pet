package com.dc.pet.controller;

import com.dc.pet.dto.BreedRequest;
import com.dc.pet.dto.BreedResponse;
import com.dc.pet.dto.OnCreate;
import com.dc.pet.service.BreedService;
import jakarta.validation.Valid;
import jakarta.validation.groups.Default;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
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
 * API REST de razas.
 */
@RestController
@RequestMapping("/api/v1/breeds")
@RequiredArgsConstructor
public class BreedController {

    private final BreedService breedService;

    /** Lista las razas ordenadas por nombre; {@code speciesId} filtra por especie. */
    @GetMapping
    public PagedModel<BreedResponse> list(@RequestParam(required = false) Long speciesId,
                                          @SortDefault("name") Pageable pageable) {
        return new PagedModel<>(breedService.findAll(speciesId, pageable));
    }

    @GetMapping("/{id}")
    public BreedResponse get(@PathVariable Long id) {
        return breedService.findById(id);
    }

    /** Al crear se aplica además el grupo OnCreate: speciesId es obligatorio. */
    @PostMapping
    public ResponseEntity<BreedResponse> create(
            @Validated({Default.class, OnCreate.class}) @RequestBody BreedRequest request) {
        BreedResponse created = breedService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    public BreedResponse update(@PathVariable Long id, @Valid @RequestBody BreedRequest request) {
        return breedService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        breedService.delete(id);
    }
}
