package com.edu.k12tutor.service;

import com.edu.k12tutor.dto.JuniorDTOs.StateDTO;
import com.edu.k12tutor.entity.JuniorSubjectState;
import com.edu.k12tutor.mapper.JuniorStateMapper;
import com.edu.k12tutor.mapper.UserMapper;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class JuniorStateServiceTest {

    @Test
    void failedOnboardingRestartsFromQuestionOneAndClearsPartialState() {
        JuniorStateMapper mapper = mock(JuniorStateMapper.class);
        JuniorStateService service = new JuniorStateService(
                mapper, mock(UserMapper.class), mock(DataSource.class));
        JuniorSubjectState state = new JuniorSubjectState();
        state.setId(31L);
        state.setOnboardingCompleted(1);
        state.setWorkflowStage("FAILED");
        state.setProfileJson("partial-profile");
        state.setChapterSeq(3);
        state.setChapterId(88L);
        state.setChapterTitle("失败章节");
        state.setPathId(99L);
        state.setResourcePlanJson("{\"status\":\"FAILED\"}");
        state.setResourcesJson("[{\"resourceKey\":\"partial\"}]");
        state.setResourceHistoryJson("[{\"batchId\":\"completed-history\"}]");
        state.setProgressJson("{\"partial\":true}");
        state.setEvaluationJson("{\"score\":0}");

        service.restartFailedOnboarding(state);

        assertFalse(state.getOnboardingCompleted() == 1);
        assertEquals("ONBOARDING", state.getWorkflowStage());
        assertEquals(1, state.getChapterSeq());
        assertNull(state.getProfileJson());
        assertNull(state.getChapterId());
        assertNull(state.getPathId());
        assertNull(state.getResourcePlanJson());
        assertEquals("[]", state.getResourcesJson());
        assertEquals("{}", state.getProgressJson());
        assertNull(state.getEvaluationJson());
        assertEquals("[{\"batchId\":\"completed-history\"}]", state.getResourceHistoryJson());
        verify(mapper).update(state);
    }

    @Test
    void completedWorkflowExposesLatestArchivedResourcesForReview() {
        JuniorStateService service = new JuniorStateService(
                mock(JuniorStateMapper.class), mock(UserMapper.class), mock(DataSource.class));
        JuniorSubjectState state = new JuniorSubjectState();
        state.setUserId(19L);
        state.setSubject("信息科技");
        state.setStage(1);
        state.setTextbook("人教版信息科技一年级上册");
        state.setOnboardingCompleted(1);
        state.setWorkflowStage("COMPLETED");
        state.setResourcesJson("[]");
        state.setProgressJson("{}");
        state.setResourceHistoryJson("""
                [{"batchId":"latest","resources":[
                  {"resourceKey":"chapter-1-storybook","sequence":1,"kind":"storybook","title":"AI小伙伴"}
                ]}]
                """);

        StateDTO dto = service.toDTO(state);

        assertEquals(1, dto.getResources().size());
        assertEquals("chapter-1-storybook", dto.getResources().get(0).getResourceKey());
        assertTrue(dto.getResources().get(0).getCompleted());
        assertTrue(dto.getResources().get(0).getUnlocked());
        assertEquals(1, dto.getResourceHistory().size());
    }

    @Test
    void juniorAndSeniorResourcesAreOrderedAndAllUnlocked() {
        JuniorStateService service = new JuniorStateService(
                mock(JuniorStateMapper.class), mock(UserMapper.class), mock(DataSource.class));
        JuniorSubjectState state = new JuniorSubjectState();
        state.setUserId(21L);
        state.setSubject("人工智能通识");
        state.setStage(3);
        state.setTextbook("浙教版人工智能通识七年级上册");
        state.setWorkflowStage("READY");
        state.setResourcesJson("""
                [
                  {"resourceKey":"node-2-quiz","sequence":4,"kind":"quiz","pathNodeId":102},
                  {"resourceKey":"node-1-ppt","sequence":1,"kind":"ppt","pathNodeId":101},
                  {"resourceKey":"node-2-video","sequence":3,"kind":"video","pathNodeId":102},
                  {"resourceKey":"node-1-quiz","sequence":2,"kind":"quiz","pathNodeId":101}
                ]
                """);
        state.setProgressJson("{}");
        state.setResourceHistoryJson("[]");

        StateDTO dto = service.toDTO(state);

        assertEquals(List.of(1, 2, 3, 4), dto.getResources().stream()
                .map(item -> item.getSequence()).toList());
        assertTrue(dto.getResources().stream().allMatch(item -> Boolean.TRUE.equals(item.getUnlocked())));
        assertTrue(dto.getResources().stream().noneMatch(item -> Boolean.TRUE.equals(item.getCompleted())));
    }
}
