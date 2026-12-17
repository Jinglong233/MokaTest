package com.mokatest.platform.demos.qa.knowledge.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.qa.knowledge.domain.KnowledgeChunk;
import com.mokatest.platform.demos.qa.knowledge.domain.KnowledgeDoc;
import com.mokatest.platform.demos.qa.knowledge.dto.KnowledgeSaveRequest;
import com.mokatest.platform.demos.qa.knowledge.enums.KnowledgeDocTypeEnum;
import com.mokatest.platform.demos.qa.knowledge.enums.KnowledgeIndexStatusEnum;
import com.mokatest.platform.demos.qa.knowledge.mapper.KnowledgeChunkMapper;
import com.mokatest.platform.demos.qa.knowledge.mapper.KnowledgeDocMapper;
import com.mokatest.platform.demos.service.ProjectPermissionChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 知识库文档管理：增删改查、上传、切片预览与索引重建入口。
 */
@Service
@RequiredArgsConstructor
public class KnowledgeDocService {

    private final KnowledgeDocMapper docMapper;
    private final KnowledgeChunkMapper chunkMapper;
    private final KnowledgeIndexService indexService;
    private final ProjectPermissionChecker permissionChecker;

    public SaResult list(String keyword) {
        Integer projectId = requireProjectId();
        QueryWrapper<KnowledgeDoc> query = new QueryWrapper<>();
        query.eq("project_id", projectId)
                .select("id", "title", "doc_type", "index_status", "cite_count",
                        "create_user_id", "update_user_id", "create_time", "update_time")
                .orderByDesc("update_time");
        if (StringUtils.hasText(keyword)) {
            query.like("title", keyword.trim());
        }
        List<KnowledgeDoc> docs = docMapper.selectList(query);
        Map<Long, Long> chunkCounts = chunkCounts(projectId, docs);
        List<Map<String, Object>> views = docs.stream()
                .map(doc -> toListItem(doc, chunkCounts.getOrDefault(doc.getId(), 0L)))
                .toList();
        return SaResult.ok().setData(views);
    }

    public SaResult detail(Long id) {
        Integer projectId = requireProjectId();
        KnowledgeDoc doc = requireDoc(id, projectId);
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", doc.getId());
        view.put("title", doc.getTitle());
        view.put("docType", docTypeLabel(doc.getDocType()));
        view.put("content", doc.getContent());
        view.put("indexStatus", KnowledgeIndexStatusEnum.labelOf(doc.getIndexStatus()));
        return SaResult.ok().setData(view);
    }

    public SaResult save(KnowledgeSaveRequest request) {
        Integer projectId = requireProjectId();
        int userId = StpUtil.getLoginIdAsInt();
        if (request == null) {
            throw new BusinessException("保存内容不能为空");
        }
        String title = request.getTitle() == null ? "" : request.getTitle().trim();
        if (!StringUtils.hasText(title)) {
            throw new BusinessException("文档标题不能为空");
        }
        if (title.length() > 200) {
            throw new BusinessException("文档标题不能超过200字");
        }
        if (!StringUtils.hasText(request.getContent())) {
            throw new BusinessException("文档内容不能为空");
        }
        KnowledgeDocTypeEnum type = request.getDocType() == null
                ? KnowledgeDocTypeEnum.MD
                : KnowledgeDocTypeEnum.fromLabel(request.getDocType());
        if (type == null || !type.isSupported()) {
            throw new BusinessException("仅支持 MD、TXT 文档类型");
        }
        Date now = new Date();
        Long docId;
        if (request.getId() == null) {
            KnowledgeDoc doc = new KnowledgeDoc();
            doc.setProjectId(projectId);
            doc.setTitle(title);
            doc.setDocType(type.getCode());
            doc.setContent(request.getContent());
            doc.setIndexStatus(KnowledgeIndexStatusEnum.PENDING.getCode());
            doc.setCiteCount(0);
            doc.setCreateUserId(userId);
            doc.setUpdateUserId(userId);
            doc.setCreateTime(now);
            doc.setUpdateTime(now);
            docMapper.insert(doc);
            docId = doc.getId();
        } else {
            requireDoc(request.getId(), projectId);
            docMapper.update(null, new UpdateWrapper<KnowledgeDoc>()
                    .eq("id", request.getId())
                    .eq("project_id", projectId)
                    .set("title", title)
                    .set("doc_type", type.getCode())
                    .set("content", request.getContent())
                    .set("index_status", KnowledgeIndexStatusEnum.PENDING.getCode())
                    .set("index_error", null)
                    .set("update_user_id", userId)
                    .set("update_time", now));
            docId = request.getId();
        }
        indexService.indexDoc(docId, projectId);
        return SaResult.ok("已保存").setData(Map.of("id", docId));
    }

    public SaResult upload(MultipartFile file) {
        Integer projectId = requireProjectId();
        int userId = StpUtil.getLoginIdAsInt();
        if (file == null || file.isEmpty()) {
            throw new BusinessException("上传文件不能为空");
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String fileName = Paths.get(original).getFileName().toString();
        KnowledgeDocTypeEnum type = KnowledgeDocTypeEnum.fromFileName(fileName);
        if (type == null) {
            throw new BusinessException("仅支持上传 MD、TXT 文件");
        }
        String content;
        try {
            content = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new BusinessException("文件读取失败");
        }
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }
        if (!StringUtils.hasText(content)) {
            throw new BusinessException("文档内容不能为空");
        }
        String title = StringUtils.hasText(fileName) ? fileName : "未命名文档";
        if (title.length() > 200) {
            title = title.substring(0, 200);
        }
        Date now = new Date();
        KnowledgeDoc doc = new KnowledgeDoc();
        doc.setProjectId(projectId);
        doc.setTitle(title);
        doc.setDocType(type.getCode());
        doc.setContent(content);
        doc.setIndexStatus(KnowledgeIndexStatusEnum.PENDING.getCode());
        doc.setCiteCount(0);
        doc.setCreateUserId(userId);
        doc.setUpdateUserId(userId);
        doc.setCreateTime(now);
        doc.setUpdateTime(now);
        docMapper.insert(doc);
        indexService.indexDoc(doc.getId(), projectId);
        return SaResult.ok("上传成功，索引构建中").setData(Map.of("id", doc.getId()));
    }

    public SaResult delete(Long id) {
        Integer projectId = requireProjectId();
        requireDoc(id, projectId);
        docMapper.update(null, new UpdateWrapper<KnowledgeDoc>()
                .eq("id", id)
                .eq("project_id", projectId)
                .set("is_deleted", 1)
                .set("deleted_at", new Date()));
        chunkMapper.delete(new QueryWrapper<KnowledgeChunk>().eq("doc_id", id));
        return SaResult.ok("已删除");
    }

    public SaResult chunks(Long docId) {
        Integer projectId = requireProjectId();
        requireDoc(docId, projectId);
        return SaResult.ok().setData(chunkMapper.selectViews(docId, projectId));
    }

    public SaResult rebuildIndex(Long id) {
        Integer projectId = requireProjectId();
        requireDoc(id, projectId);
        docMapper.update(null, new UpdateWrapper<KnowledgeDoc>()
                .eq("id", id)
                .eq("project_id", projectId)
                .set("index_status", KnowledgeIndexStatusEnum.PENDING.getCode())
                .set("index_error", null));
        indexService.indexDoc(id, projectId);
        return SaResult.ok("已触发重建");
    }

    public SaResult rebuildAll() {
        if (!permissionChecker.isSuperAdmin(StpUtil.getLoginIdAsString())) {
            throw new BusinessException("仅超级管理员可执行全量重建");
        }
        List<KnowledgeDoc> docs = docMapper.selectList(new QueryWrapper<KnowledgeDoc>()
                .select("id", "project_id"));
        for (KnowledgeDoc doc : docs) {
            docMapper.update(null, new UpdateWrapper<KnowledgeDoc>()
                    .eq("id", doc.getId())
                    .set("index_status", KnowledgeIndexStatusEnum.PENDING.getCode())
                    .set("index_error", null));
            indexService.indexDoc(doc.getId(), doc.getProjectId());
        }
        return SaResult.ok("已触发全量重建").setData(docs.size());
    }

    private Integer requireProjectId() {
        Integer projectId = ProjectContextHolder.getProjectId();
        if (projectId == null) {
            throw new BusinessException("缺少项目上下文（X-Project-Id）");
        }
        return projectId;
    }

    private KnowledgeDoc requireDoc(Long id, Integer projectId) {
        if (id == null) {
            throw new BusinessException("文档ID不能为空");
        }
        KnowledgeDoc doc = docMapper.selectOne(new QueryWrapper<KnowledgeDoc>()
                .eq("id", id).eq("project_id", projectId));
        if (doc == null) {
            throw new BusinessException("文档不存在");
        }
        return doc;
    }

    private Map<Long, Long> chunkCounts(Integer projectId, List<KnowledgeDoc> docs) {
        if (docs.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = docs.stream().map(KnowledgeDoc::getId).toList();
        List<KnowledgeChunk> rows = chunkMapper.selectList(new QueryWrapper<KnowledgeChunk>()
                .select("doc_id")
                .eq("project_id", projectId)
                .in("doc_id", ids));
        return rows.stream().collect(Collectors.groupingBy(KnowledgeChunk::getDocId, Collectors.counting()));
    }

    private Map<String, Object> toListItem(KnowledgeDoc doc, Long chunkCount) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", doc.getId());
        item.put("title", doc.getTitle());
        item.put("docType", docTypeLabel(doc.getDocType()));
        item.put("indexStatus", KnowledgeIndexStatusEnum.labelOf(doc.getIndexStatus()));
        item.put("citeCount", doc.getCiteCount() == null ? 0 : doc.getCiteCount());
        item.put("chunkCount", chunkCount);
        item.put("createUserId", doc.getCreateUserId());
        item.put("updateUserId", doc.getUpdateUserId());
        item.put("createTime", doc.getCreateTime());
        item.put("updateTime", doc.getUpdateTime());
        return item;
    }

    private static String docTypeLabel(Integer code) {
        KnowledgeDocTypeEnum type = KnowledgeDocTypeEnum.fromCode(code);
        return type == null ? null : type.getLabel();
    }
}
