package com.mokatest.platform.demos.qa.knowledge.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import com.mokatest.platform.demos.qa.knowledge.dto.KnowledgeSaveRequest;
import com.mokatest.platform.demos.qa.knowledge.service.KnowledgeDocService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 知识库文档接口（项目级）。
 */
@RestController
@RequestMapping("/knowledge")
@RequiredArgsConstructor
public class KnowledgeController {

    private final KnowledgeDocService knowledgeDocService;

    @SaCheckPermission("knowledge:view")
    @GetMapping("/list")
    public SaResult list(@RequestParam(required = false) String keyword) {
        return knowledgeDocService.list(keyword);
    }

    @SaCheckPermission("knowledge:view")
    @GetMapping("/detail")
    public SaResult detail(@RequestParam Long id) {
        return knowledgeDocService.detail(id);
    }

    @SaCheckPermission(value = {"knowledge:create", "knowledge:update"}, mode = SaMode.OR)
    @PostMapping("/save")
    public SaResult save(@RequestBody KnowledgeSaveRequest request) {
        StpUtil.checkPermission(request != null && request.getId() != null ? "knowledge:update" : "knowledge:create");
        return knowledgeDocService.save(request);
    }

    @SaCheckPermission("knowledge:create")
    @PostMapping("/upload")
    public SaResult upload(@RequestParam("file") MultipartFile file) {
        return knowledgeDocService.upload(file);
    }

    @SaCheckPermission("knowledge:delete")
    @PostMapping("/delete/{id}")
    public SaResult delete(@PathVariable Long id) {
        return knowledgeDocService.delete(id);
    }

    @SaCheckPermission("knowledge:view")
    @GetMapping("/chunks")
    public SaResult chunks(@RequestParam Long docId) {
        return knowledgeDocService.chunks(docId);
    }

    @SaCheckPermission("knowledge:update")
    @PostMapping("/rebuildIndex/{id}")
    public SaResult rebuildIndex(@PathVariable Long id) {
        return knowledgeDocService.rebuildIndex(id);
    }

    @SaCheckPermission("knowledge:update")
    @PostMapping("/rebuildAll")
    public SaResult rebuildAll() {
        return knowledgeDocService.rebuildAll();
    }
}
