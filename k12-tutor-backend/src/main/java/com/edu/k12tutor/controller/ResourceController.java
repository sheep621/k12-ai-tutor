package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.ResourceDTOs.ResourceDTO;
import com.edu.k12tutor.dto.ResourceDTOs.ResourceGenerateReq;
import com.edu.k12tutor.service.ResourceService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * ============================================================
 * 多模态资源接口控制器 (契约 1.4)
 * ------------------------------------------------------------
 * GET  /api/resource/list      资源列表
 * POST /api/resource/generate  生成资源(doc/ppt/video)
 * POST /api/resource/upload    上传资源文件(multipart)
 * GET  /api/resource/detail    资源详情
 * ============================================================
 */
@RestController
@RequestMapping("/api/resource")
@RequiredArgsConstructor
public class ResourceController {

    private final ResourceService resourceService;

    /**
     * 资源列表: 可按 type/stage/subject 过滤
     */
    @GetMapping("/list")
    public R<List<ResourceDTO>> list(@RequestParam Long userId,
                                     @RequestParam(required = false) String type,
                                     @RequestParam(required = false) Integer stage,
                                     @RequestParam(required = false) String subject) {
        return R.ok(resourceService.list(userId, type, stage, subject));
    }

    /**
     * 生成资源: 智能体优先, 失败降级 mock
     */
    @PostMapping("/generate")
    public R<ResourceDTO> generate(@RequestBody ResourceGenerateReq req) {
        return R.ok(resourceService.generate(req));
    }

    /**
     * 上传资源: multipart 表单 file,userId,title,type,topic,stage,subject
     * 返回 {resourceId, url}
     */
    @PostMapping("/upload")
    public R<ResourceDTO> upload(@RequestParam("file") MultipartFile file,
                                 @RequestParam Long userId,
                                 @RequestParam(required = false) String title,
                                 @RequestParam(required = false) String type,
                                 @RequestParam(required = false) String topic,
                                 @RequestParam(required = false) Integer stage,
                                 @RequestParam(required = false) String subject,
                                 @RequestParam(required = false) String textbook) {
        return R.ok(resourceService.upload(file, userId, title, type, topic, stage, subject, textbook));
    }

    /**
     * 资源详情
     */
    @GetMapping("/detail")
    public R<ResourceDTO> detail(@RequestParam Long resourceId) {
        return R.ok(resourceService.detail(resourceId));
    }
}
