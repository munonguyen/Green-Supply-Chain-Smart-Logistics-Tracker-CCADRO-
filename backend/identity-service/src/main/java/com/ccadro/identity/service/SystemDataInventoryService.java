package com.ccadro.identity.service;

import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.repository.custom.SystemDataInventoryRepositoryCustom;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class SystemDataInventoryService {
    private final SystemDataInventoryRepositoryCustom queries;

    public Map<String, Object> inventory() {
        return queries.inventory();
    }
}
