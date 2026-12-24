package com.taskcenter.service;

import com.taskcenter.dto.LabelDto;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.Label;
import com.taskcenter.model.User;
import com.taskcenter.repository.LabelRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class LabelService {

    private final LabelRepository labelRepository;
    private final WorkspaceAuthorizationService authorizationService;
    private final CacheManager cacheManager;

    public LabelService(LabelRepository labelRepository,
                        WorkspaceAuthorizationService authorizationService, CacheManager cacheManager) {
        this.labelRepository = labelRepository;
        this.authorizationService = authorizationService;
        this.cacheManager = cacheManager;
    }

    @Transactional(readOnly = true)
    public List<LabelDto> getLabels(String workspaceId, User currentUser) {
        authorizationService.checkAccess(workspaceId, currentUser);
        // The access check must run before every cache read, including cache hits.
        Cache cache = cacheManager.getCache("labels");
        if (cache != null) {
            Cache.ValueWrapper hit = cache.get(workspaceId);
            if (hit != null) {
                @SuppressWarnings("unchecked")
                List<LabelDto> labels = (List<LabelDto>) hit.get();
                return labels;
            }
        }
        List<LabelDto> labels = labelRepository.findByWorkspaceId(workspaceId)
                .stream()
                .map(LabelDto::fromEntity)
                .toList();
        if (cache != null) cache.put(workspaceId, labels);
        return labels;
    }

    @Transactional
    @CacheEvict(value = "labels", key = "#workspaceId")
    public LabelDto createLabel(String workspaceId, LabelDto req, User currentUser) {
        authorizationService.checkAdmin(workspaceId, currentUser);

        Label label = Label.builder()
                .workspaceId(workspaceId)
                .name(req.getName())
                .color(req.getColor())
                .build();

        Label saved = labelRepository.save(label);
        return LabelDto.fromEntity(saved);
    }

    @Transactional
    @CacheEvict(value = "labels", key = "#workspaceId")
    public LabelDto updateLabel(String workspaceId, String id, LabelDto req, User currentUser) {
        authorizationService.checkAdmin(workspaceId, currentUser);

        Label label = labelRepository.findByIdAndWorkspaceId(id, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Label topilmadi: " + id));

        if (req.getName() != null && !req.getName().isBlank()) {
            label.setName(req.getName().trim());
        }
        if (req.getColor() != null && !req.getColor().isBlank()) {
            label.setColor(req.getColor().trim());
        }
        label.setUpdatedAt(com.taskcenter.util.AppTime.nowUtc());

        Label saved = labelRepository.save(label);
        return LabelDto.fromEntity(saved);
    }

    @Transactional
    @CacheEvict(value = "labels", key = "#workspaceId")
    public void deleteLabel(String workspaceId, String id, User currentUser) {
        authorizationService.checkAdmin(workspaceId, currentUser);

        Label label = labelRepository.findByIdAndWorkspaceId(id, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Label topilmadi: " + id));

        labelRepository.deleteById(id);
    }
}
