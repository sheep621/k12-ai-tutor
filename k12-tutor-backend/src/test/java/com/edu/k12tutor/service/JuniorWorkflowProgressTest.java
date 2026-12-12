package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.ResourcePlanAgentClient;
import com.edu.k12tutor.agent.ResourcePlanAgentClient.JuniorResourceSpec;
import com.edu.k12tutor.agent.StudyProfileAgentClient;
import com.edu.k12tutor.dto.JuniorDTOs.ResourceItem;
import com.edu.k12tutor.dto.PathDTOs.NodeDTO;
import com.edu.k12tutor.dto.PathDTOs.PathDTO;
import com.edu.k12tutor.entity.JuniorSubjectState;
import com.edu.k12tutor.mapper.JuniorStateMapper;
import com.edu.k12tutor.mapper.KnowledgeMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JuniorWorkflowProgressTest {

    @Test
    void fallbackBindingDiversifiesLearningResourcesAndSuppliesScores() {
        JuniorWorkflowService service = service(mock(JuniorStateService.class), mock(PathService.class));
        String chapterTopic = "第一章：知识点一、知识点二、知识点三、知识点四";
        List<JuniorResourceSpec> genericFallback = List.of(
                new JuniorResourceSpec("ppt", chapterTopic, "第一章重点课件"),
                new JuniorResourceSpec("mindmap", chapterTopic, "第一章思维导图"),
                new JuniorResourceSpec("video", chapterTopic, "第一章教学视频"),
                new JuniorResourceSpec("animation", chapterTopic, "第一章无声动画"),
                new JuniorResourceSpec("quiz", chapterTopic, "第一章综合练习"));

        List<JuniorResourceSpec> bound = service.bindSpecsToPath(
                genericFallback, diversePath(), "第一章", "人工智能通识");

        List<JuniorResourceSpec> learning = bound.stream()
                .filter(spec -> !List.of("quiz", "code").contains(spec.type()))
                .toList();
        assertEquals(4, learning.size());
        assertEquals(List.of("ppt", "mindmap", "video", "animation"),
                learning.stream().map(JuniorResourceSpec::type).toList());
        assertTrue(learning.stream().allMatch(spec -> spec.score() != null && spec.score() > 0));
        assertTrue(bound.stream().filter(spec -> "quiz".equals(spec.type()))
                .allMatch(spec -> spec.score() != null && spec.score() > 0));
        List<JuniorResourceSpec> codeTasks = bound.stream()
                .filter(spec -> "code".equals(spec.type())).toList();
        assertEquals(1, codeTasks.size());
        assertEquals(44L, codeTasks.get(0).pathNodeId());
        assertEquals("demo", codeTasks.get(0).codeMode());
        assertTrue(codeTasks.get(0).score() != null && codeTasks.get(0).score() > 0);
        assertTrue(bound.stream().allMatch(spec -> spec.pathNodeId() != null));
    }

    @Test
    void aiProgrammingPathNodeRequiresStudentCoreCode() {
        JuniorWorkflowService service = service(mock(JuniorStateService.class), mock(PathService.class));
        NodeDTO node = new NodeDTO(55L, 1, "Python数据处理", "Python数据处理", "code", "doing");
        PathDTO path = new PathDTO(102L, "Python人工智能实践", "人工智能通识", List.of(node),
                2L, "Python人工智能实践", "人工智能通识高中教材");

        List<JuniorResourceSpec> bound = service.bindSpecsToPath(List.of(), path,
                "Python人工智能实践", "人工智能通识");

        JuniorResourceSpec code = bound.stream().filter(spec -> "code".equals(spec.type())).findFirst().orElseThrow();
        assertEquals("practice", code.codeMode());
        assertTrue(code.objective().contains("核心Python代码"));
    }

    @Test
    void completingLaterNodeEarlyDoesNotMarkItDone() {
        JuniorStateService stateService = mock(JuniorStateService.class);
        PathService pathService = mock(PathService.class);
        JuniorWorkflowService service = service(stateService, pathService);
        JuniorSubjectState state = state(100L);
        List<ResourceItem> resources = resources();
        Map<String, Boolean> progress = Map.of(
                "n2-learning", true,
                "n2-practice", true);
        when(pathService.current(7L, "人工智能通识", 3)).thenReturn(path());
        when(stateService.isCompleted(org.mockito.ArgumentMatchers.any(ResourceItem.class),
                org.mockito.ArgumentMatchers.eq(progress), org.mockito.ArgumentMatchers.eq(resources)))
                .thenAnswer(invocation -> progress.getOrDefault(
                        invocation.<ResourceItem>getArgument(0).getResourceKey(), false));

        assertFalse(service.reconcilePathProgress(state, resources, progress));

        verify(pathService, never()).updateProgress(11L, "done");
        verify(pathService, never()).updateProgress(22L, "done");
    }

    @Test
    void laterEligibleNodeSettlesAfterPreviousNodeBecomesComplete() {
        JuniorStateService stateService = mock(JuniorStateService.class);
        PathService pathService = mock(PathService.class);
        JuniorWorkflowService service = service(stateService, pathService);
        JuniorSubjectState state = state(100L);
        List<ResourceItem> resources = resources();
        Map<String, Boolean> progress = Map.of(
                "n1-learning", true,
                "n1-practice", true,
                "n2-learning", true,
                "n2-practice", true);
        when(pathService.current(7L, "人工智能通识", 3)).thenReturn(path());
        when(stateService.isCompleted(org.mockito.ArgumentMatchers.any(ResourceItem.class),
                org.mockito.ArgumentMatchers.eq(progress), org.mockito.ArgumentMatchers.eq(resources)))
                .thenAnswer(invocation -> progress.getOrDefault(
                        invocation.<ResourceItem>getArgument(0).getResourceKey(), false));

        service.reconcilePathProgress(state, resources, progress);

        verify(pathService).updateProgress(11L, "done");
        verify(pathService).updateProgress(22L, "done");
    }

    private JuniorWorkflowService service(JuniorStateService stateService, PathService pathService) {
        return new JuniorWorkflowService(stateService, mock(JuniorStateMapper.class), mock(KnowledgeMapper.class),
                mock(StudyProfileAgentClient.class), mock(ContentSafetyService.class), mock(ResourcePlanAgentClient.class),
                mock(StorybookService.class), mock(QuizService.class), mock(ResourceService.class),
                mock(AnimationService.class), pathService, mock(EvaluationService.class), mock(ProfileService.class),
                (Executor) Runnable::run);
    }

    private JuniorSubjectState state(Long pathId) {
        JuniorSubjectState state = new JuniorSubjectState();
        state.setUserId(7L);
        state.setSubject("人工智能通识");
        state.setStage(3);
        state.setPathId(pathId);
        return state;
    }

    private PathDTO path() {
        NodeDTO first = new NodeDTO(11L, 1, "知识点一", "知识点一", "ppt", "doing");
        NodeDTO second = new NodeDTO(22L, 2, "知识点二", "知识点二", "video", "pending");
        return new PathDTO(100L, "第一章", "人工智能通识", List.of(first, second),
                1L, "第一章", "浙教版人工智能通识七年级上册");
    }

    private PathDTO diversePath() {
        List<NodeDTO> nodes = List.of(
                new NodeDTO(11L, 1, "知识点一", "知识点一", "ppt", "doing"),
                new NodeDTO(22L, 2, "知识点二", "知识点二", "ppt", "pending"),
                new NodeDTO(33L, 3, "知识点三", "知识点三", "ppt", "pending"),
                new NodeDTO(44L, 4, "知识点四", "知识点四", "ppt", "pending"));
        nodes.forEach(node -> assertNotNull(node.getNodeId()));
        return new PathDTO(101L, "第一章", "人工智能通识", nodes,
                1L, "第一章", "浙教版人工智能通识七年级上册");
    }

    private List<ResourceItem> resources() {
        return List.of(
                item("n1-learning", "ppt", 11L),
                item("n1-practice", "quiz", 11L),
                item("n2-learning", "video", 22L),
                item("n2-practice", "quiz", 22L));
    }

    private ResourceItem item(String key, String kind, Long nodeId) {
        ResourceItem item = new ResourceItem();
        item.setResourceKey(key);
        item.setKind(kind);
        item.setPathNodeId(nodeId);
        return item;
    }
}
