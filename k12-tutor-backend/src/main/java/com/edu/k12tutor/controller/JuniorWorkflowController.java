package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.JuniorDTOs.OnboardingReq;
import com.edu.k12tutor.dto.JuniorDTOs.ProgressReq;
import com.edu.k12tutor.dto.JuniorDTOs.StateDTO;
import com.edu.k12tutor.service.JuniorStateService;
import com.edu.k12tutor.service.JuniorWorkflowService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** 小学低年级首次画像与后台自动编排接口。 */
@RestController
@RequestMapping("/api/junior")
@RequiredArgsConstructor
public class JuniorWorkflowController {
    private final JuniorStateService stateService;
    private final JuniorWorkflowService workflowService;

    @GetMapping("/state")
    public R<StateDTO> state(@RequestParam(name = "userId") Long userId,
                             @RequestParam(name = "subject") String subject,
                             @RequestParam(name = "stage", required = false) Integer stage) {
        int effectiveStage = stage == null ? 1 : stage;
        StateDTO current = stateService.get(userId, subject, effectiveStage);
        if ((effectiveStage == 3 || effectiveStage == 4) && current != null
                && "RESOURCE_GENERATING".equals(current.getWorkflowStage())) {
            workflowService.recoverInterruptedResourceGeneration(userId, subject, effectiveStage);
            current = stateService.get(userId, subject, effectiveStage);
        }
        if (effectiveStage == 2 && current != null && Boolean.TRUE.equals(current.getOnboardingCompleted())) {
            StateDTO upgraded = workflowService.ensureSeniorMinimumResources(userId, subject);
            if (upgraded != null) current = upgraded;
        }
        return R.ok(current);
    }

    @PostMapping("/onboarding")
    public R<StateDTO> onboarding(@RequestBody OnboardingReq req) { return R.ok(workflowService.submitOnboarding(req)); }

    /** A failed initial workflow restarts from question one and replaces partial generated state. */
    @PostMapping("/onboarding/restart")
    public R<StateDTO> restartOnboarding(@RequestBody OnboardingReq req) { return R.ok(workflowService.restartFailedOnboarding(req)); }

    /** 高中资源中心手动重新执行当前章节的画像、路径、资源规划与生成链路。 */
    @PostMapping("/regenerate")
    public R<StateDTO> regenerate(@RequestBody OnboardingReq req) { return R.ok(workflowService.regenerateHighSchool(req)); }

    /** 参考 ai-tutor 的两阶段资源生成：先生成 DRAFT 策划方案。 */
    @PostMapping("/resource-plan")
    public R<StateDTO> resourcePlan(@RequestBody OnboardingReq req) { return R.ok(workflowService.planHighSchoolResources(req)); }

    /** 用户确认 DRAFT 后启动后台资源生成，旧资源在新批次成功后归档。 */
    @PostMapping("/resource-plan/confirm")
    public R<StateDTO> confirmResourcePlan(@RequestBody OnboardingReq req) { return R.ok(workflowService.confirmHighSchoolResourcePlan(req)); }

    @PutMapping("/progress")
    public R<StateDTO> progress(@RequestBody ProgressReq req) { return R.ok(workflowService.markProgress(req)); }
}
