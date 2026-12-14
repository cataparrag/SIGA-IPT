package cl.ipt.siga.service;

import cl.ipt.siga.dto.SubjectRequest;
import cl.ipt.siga.dto.SubjectResponse;
import cl.ipt.siga.exception.BadRequestException;
import cl.ipt.siga.exception.ConflictException;
import cl.ipt.siga.exception.NotFoundException;
import cl.ipt.siga.model.*;
import cl.ipt.siga.repository.AcademicRecordRepository;
import cl.ipt.siga.repository.SectionRepository;
import cl.ipt.siga.repository.SubjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static cl.ipt.siga.service.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SubjectServiceTest {

    @Mock SubjectRepository subjectRepository;
    @Mock SectionRepository sectionRepository;
    @Mock AcademicRecordRepository academicRecordRepository;
    @Mock StudyPlanService studyPlanService;
    @InjectMocks SubjectService service;

    private final StudyPlan plan = plan(1, career(1, CareerStatus.ACTIVE), StudyPlanStatus.CURRENT);
    private final StudyPlan otherPlan = plan(2, career(2, CareerStatus.ACTIVE), StudyPlanStatus.CURRENT);
    private final Subject tap101 = subject(1, plan, "TAP101", 1);
    private final Subject tap102 = subject(2, plan, "TAP102", 1);

    @BeforeEach
    void setUp() {
        when(studyPlanService.getStudyPlan(1L)).thenReturn(plan);
        when(subjectRepository.findById(1L)).thenReturn(Optional.of(tap101));
        when(subjectRepository.findById(2L)).thenReturn(Optional.of(tap102));
        when(subjectRepository.save(any(Subject.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static SubjectRequest request(int semester, int t, int e, int l, int sct, List<Long> prerequisites) {
        return new SubjectRequest("TAP201", "Programación II", semester, t, e, l, sct, prerequisites);
    }

    @Test
    void findByStudyPlan_returnsItsSubjects() {
        when(subjectRepository.findByStudyPlanIdOrderBySemesterAscCodeAsc(1L)).thenReturn(List.of(tap101, tap102));

        assertThat(service.findByStudyPlan(1L)).extracting(SubjectResponse::code).containsExactly("TAP101", "TAP102");
    }

    @Test
    void findById_showsTelAndTotalHours() {
        SubjectResponse response = service.findById(1L);

        assertThat(response.tel()).isEqualTo("2-2-0");
        assertThat(response.totalHours()).isEqualTo(4);
    }

    @Test
    void findById_unknownSubject_throwsNotFound() {
        assertThatThrownBy(() -> service.findById(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void create_withoutPrerequisites_savesIt() {
        SubjectResponse response = service.create(1L, request(1, 2, 2, 2, 6, null));

        assertThat(response.code()).isEqualTo("TAP201");
        assertThat(response.prerequisiteCodes()).isEmpty();
    }

    @Test
    void create_withPrerequisitesFromEarlierSemesters_savesThem() {
        SubjectResponse response = service.create(1L, request(2, 2, 2, 2, 6, List.of(1L, 2L)));

        assertThat(response.prerequisiteCodes()).containsExactly("TAP101", "TAP102");
    }

    @Test
    void create_duplicatedCodeInThePlan_throwsConflict() {
        when(subjectRepository.existsByStudyPlanIdAndCode(1L, "TAP201")).thenReturn(true);

        assertThatThrownBy(() -> service.create(1L, request(2, 2, 2, 2, 6, null))).isInstanceOf(ConflictException.class);
    }

    @ParameterizedTest(name = "semester={0}, TEL={1}-{2}-{3}, SCT={4}")
    @CsvSource({
            "0, 2, 2, 0, 5",   // semester below 1
            "5, 2, 2, 0, 5",   // semester above 4
            "1, 2, 2, 0, 0",   // SCT must be greater than 0
            "1, 2, 2, 0, 8",   // SCT must be at most 7
            "1, -1, 2, 0, 5",  // negative hours
            "1, 2, -1, 0, 5",
            "1, 2, 2, -1, 5",
            "1, 4, 2, 2, 5"    // 8 hours: must be less than 8
    })
    void create_invalidNumbers_throwsBadRequest(int semester, int t, int e, int l, int sct) {
        assertThatThrownBy(() -> service.create(1L, request(semester, t, e, l, sct, null)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void create_moreThanThreePrerequisites_throwsBadRequest() {
        assertThatThrownBy(() -> service.create(1L, request(4, 2, 2, 0, 5, List.of(1L, 2L, 3L, 4L))))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void create_prerequisiteFromTheSameSemester_throwsBadRequest() {
        assertThatThrownBy(() -> service.create(1L, request(1, 2, 2, 0, 5, List.of(1L))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("semestre anterior");
    }

    @Test
    void create_prerequisiteFromAnotherPlan_throwsBadRequest() {
        when(subjectRepository.findById(7L)).thenReturn(Optional.of(subject(7, otherPlan, "TAD101", 1)));

        assertThatThrownBy(() -> service.create(1L, request(2, 2, 2, 0, 5, List.of(7L))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("mismo plan");
    }

    @Test
    void update_changesFieldsAndPrerequisites() {
        Subject tap201 = subject(3, plan, "TAP201", 2);
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(tap201));

        SubjectResponse response = service.update(3L, request(2, 2, 0, 2, 4, List.of(1L)));

        assertThat(response.tel()).isEqualTo("2-0-2");
        assertThat(response.prerequisiteCodes()).containsExactly("TAP101");
    }

    @Test
    void update_codeUsedByAnotherSubject_throwsConflict() {
        when(subjectRepository.existsByStudyPlanIdAndCodeAndIdNot(1L, "TAP201", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, request(1, 2, 2, 0, 5, null))).isInstanceOf(ConflictException.class);
    }

    @Test
    void update_semesterNotBeforeItsDependents_throwsBadRequest() {
        Subject dependent = subject(3, plan, "TAP201", 2, tap101);
        when(subjectRepository.findByPrerequisitesId(1L)).thenReturn(List.of(dependent));

        assertThatThrownBy(() -> service.update(1L, request(2, 2, 2, 0, 5, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("TAP201");
    }

    @Test
    void update_selfAsPrerequisite_throwsBadRequest() {
        assertThatThrownBy(() -> service.update(1L, request(2, 2, 2, 0, 5, List.of(1L))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("sí misma");
    }

    @Test
    void delete_unusedSubject_deletesIt() {
        service.delete(1L);

        verify(subjectRepository).delete(tap101);
    }

    @Test
    void delete_subjectInAcademicRecord_throwsConflict() {
        when(academicRecordRepository.existsBySubjectId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void delete_subjectThatIsAPrerequisite_throwsConflict() {
        when(subjectRepository.findByPrerequisitesId(1L)).thenReturn(List.of(subject(3, plan, "TAP201", 2, tap101)));

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void delete_subjectWithSections_throwsConflict() {
        when(sectionRepository.existsBySubjectId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
    }
}
