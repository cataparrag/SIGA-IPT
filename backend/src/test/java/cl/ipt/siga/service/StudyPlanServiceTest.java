package cl.ipt.siga.service;

import cl.ipt.siga.dto.StudyPlanRequest;
import cl.ipt.siga.dto.StudyPlanResponse;
import cl.ipt.siga.exception.ConflictException;
import cl.ipt.siga.exception.NotFoundException;
import cl.ipt.siga.model.*;
import cl.ipt.siga.repository.StudentRepository;
import cl.ipt.siga.repository.StudyPlanRepository;
import cl.ipt.siga.repository.SubjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static cl.ipt.siga.service.TestData.career;
import static cl.ipt.siga.service.TestData.plan;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StudyPlanServiceTest {

    @Mock StudyPlanRepository studyPlanRepository;
    @Mock SubjectRepository subjectRepository;
    @Mock StudentRepository studentRepository;
    @Mock CareerService careerService;
    @InjectMocks StudyPlanService service;

    private final Career career = career(1, CareerStatus.ACTIVE);

    @BeforeEach
    void setUp() {
        when(careerService.getCareer(1L)).thenReturn(career);
        when(studyPlanRepository.save(any(StudyPlan.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void findByCareer_returnsItsPlans() {
        when(studyPlanRepository.findByCareerId(1L)).thenReturn(List.of(plan(1, career, StudyPlanStatus.CURRENT)));

        assertThat(service.findByCareer(1L)).extracting(StudyPlanResponse::careerCode).containsExactly("C1");
    }

    @Test
    void findById_unknownPlan_throwsNotFound() {
        assertThatThrownBy(() -> service.findById(5L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void findById_existingPlan_returnsIt() {
        when(studyPlanRepository.findById(1L)).thenReturn(Optional.of(plan(1, career, StudyPlanStatus.CURRENT)));

        assertThat(service.findById(1L).identifier()).isEqualTo("2021.1");
    }

    @Test
    void create_notCurrent_keepsThePreviousCurrentPlan() {
        StudyPlanResponse response = service.create(1L, new StudyPlanRequest("2027.1", false));

        assertThat(response.status()).isEqualTo(StudyPlanStatus.NOT_CURRENT);
        verify(studyPlanRepository, never()).findByCareerIdAndStatus(any(), any());
    }

    @Test
    void create_current_turnsThePreviousCurrentPlanIntoNotCurrent() {
        StudyPlan previous = plan(1, career, StudyPlanStatus.CURRENT);
        when(studyPlanRepository.findByCareerIdAndStatus(1L, StudyPlanStatus.CURRENT)).thenReturn(Optional.of(previous));

        StudyPlanResponse response = service.create(1L, new StudyPlanRequest("2027.1", true));

        assertThat(response.status()).isEqualTo(StudyPlanStatus.CURRENT);
        assertThat(previous.getStatus()).isEqualTo(StudyPlanStatus.NOT_CURRENT);
        verify(studyPlanRepository).save(previous);
    }

    @Test
    void create_duplicatedIdentifier_throwsConflict() {
        when(studyPlanRepository.existsByCareerIdAndIdentifier(1L, "2021.3")).thenReturn(true);

        assertThatThrownBy(() -> service.create(1L, new StudyPlanRequest("2021.3", true)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void setCurrent_onTheAlreadyCurrentPlan_keepsIt() {
        StudyPlan plan = plan(1, career, StudyPlanStatus.CURRENT);
        when(studyPlanRepository.findById(1L)).thenReturn(Optional.of(plan));
        when(studyPlanRepository.findByCareerIdAndStatus(1L, StudyPlanStatus.CURRENT)).thenReturn(Optional.of(plan));

        assertThat(service.setCurrent(1L).status()).isEqualTo(StudyPlanStatus.CURRENT);
        verify(studyPlanRepository, times(1)).save(plan);
    }

    @Test
    void setCurrent_onAnotherPlan_switchesTheCurrentPlan() {
        StudyPlan previous = plan(1, career, StudyPlanStatus.CURRENT);
        StudyPlan next = plan(2, career, StudyPlanStatus.NOT_CURRENT);
        when(studyPlanRepository.findById(2L)).thenReturn(Optional.of(next));
        when(studyPlanRepository.findByCareerIdAndStatus(1L, StudyPlanStatus.CURRENT)).thenReturn(Optional.of(previous));

        service.setCurrent(2L);

        assertThat(next.getStatus()).isEqualTo(StudyPlanStatus.CURRENT);
        assertThat(previous.getStatus()).isEqualTo(StudyPlanStatus.NOT_CURRENT);
    }

    @Test
    void delete_withoutStudentsOrSubjects_deletesIt() {
        StudyPlan plan = plan(1, career, StudyPlanStatus.NOT_CURRENT);
        when(studyPlanRepository.findById(1L)).thenReturn(Optional.of(plan));

        service.delete(1L);

        verify(studyPlanRepository).delete(plan);
    }

    @Test
    void delete_withStudents_throwsConflict() {
        when(studyPlanRepository.findById(1L)).thenReturn(Optional.of(plan(1, career, StudyPlanStatus.CURRENT)));
        when(studentRepository.existsByStudyPlanId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void delete_withSubjects_throwsConflict() {
        when(studyPlanRepository.findById(1L)).thenReturn(Optional.of(plan(1, career, StudyPlanStatus.CURRENT)));
        when(subjectRepository.existsByStudyPlanId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
    }
}
