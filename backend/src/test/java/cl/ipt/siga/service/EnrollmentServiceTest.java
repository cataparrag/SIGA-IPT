package cl.ipt.siga.service;

import cl.ipt.siga.dto.EnrollmentRequest;
import cl.ipt.siga.dto.EnrollmentResponse;
import cl.ipt.siga.dto.SectionResponse;
import cl.ipt.siga.exception.BadRequestException;
import cl.ipt.siga.exception.ConflictException;
import cl.ipt.siga.exception.NotFoundException;
import cl.ipt.siga.model.*;
import cl.ipt.siga.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static cl.ipt.siga.service.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * Plan with 8 first-semester subjects (sections 1-8, no schedule conflicts between them)
 * and one second-semester subject (section 9) that requires subject 1.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EnrollmentServiceTest {

    @Mock EnrollmentRepository enrollmentRepository;
    @Mock SectionRepository sectionRepository;
    @Mock SubjectRepository subjectRepository;
    @Mock MatriculationRepository matriculationRepository;
    @Mock AcademicRecordRepository academicRecordRepository;
    @Mock StudentService studentService;
    @Mock AcademicPeriodService periodService;
    @InjectMocks EnrollmentService service;

    private static final String[][] BLOCKS = {
            {"L1", "M1"}, {"L2", "M2"}, {"L3", "M3"}, {"L4", "M4"},
            {"W1", "J1"}, {"W2", "J2"}, {"W3", "J3"}, {"W4", "J4"}, {"V1", "V2"}};

    private StudyPlan plan;
    private Student student;
    private AcademicPeriod period;
    private final List<Subject> subjects = new ArrayList<>();
    private final List<Section> sections = new ArrayList<>();
    private final List<AcademicRecord> approved = new ArrayList<>();
    private final List<Enrollment> current = new ArrayList<>();

    @BeforeEach
    void setUp() {
        plan = plan(1, career(1, CareerStatus.ACTIVE), StudyPlanStatus.CURRENT);
        student = student(1, plan, StudentStatus.REGULAR);
        period = period(1, PeriodStatus.OPEN);
        Teacher teacher = teacher(1, TeacherStatus.ACTIVE);
        for (int i = 1; i <= 8; i++) {
            subjects.add(subject(i, plan, "TAP10" + i, 1));
        }
        subjects.add(subject(9, plan, "TAP201", 2, subjects.get(0)));
        for (int i = 1; i <= 9; i++) {
            Section section = section(i, subjects.get(i - 1), period, teacher, 30, BLOCKS[i - 1]);
            sections.add(section);
            when(sectionRepository.findById((long) i)).thenReturn(Optional.of(section));
        }

        when(studentService.getStudent(1L)).thenReturn(student);
        when(periodService.getPeriod(1L)).thenReturn(period);
        when(matriculationRepository.existsByStudentIdAndPeriodId(1L, 1L)).thenReturn(true);
        when(sectionRepository.findByPeriodId(1L)).thenReturn(sections);
        when(subjectRepository.findByStudyPlanIdOrderBySemesterAscCodeAsc(1L)).thenReturn(subjects);
        when(academicRecordRepository.findByStudentIdAndResult(1L, EnrollmentResult.APPROVED)).thenReturn(approved);
        when(enrollmentRepository.findByStudentIdAndSectionPeriodId(1L, 1L)).thenReturn(current);
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private List<EnrollmentResponse> enroll(Long... sectionIds) {
        return service.enroll(1L, new EnrollmentRequest(1L, List.of(sectionIds)));
    }

    private void approve(int subjectNumber) {
        approved.add(record(subjectNumber, student, subjects.get(subjectNumber - 1), "2026-2", EnrollmentResult.APPROVED));
    }

    // ------------------------------------------------------------------ successful enrollments

    @Test
    void enroll_threeFirstSemesterSubjects_savesThemWithTheirDate() {
        List<EnrollmentResponse> result = enroll(1L, 2L, 3L);

        assertThat(result).extracting(EnrollmentResponse::subjectCode).containsExactly("TAP101", "TAP102", "TAP103");
        assertThat(result).allSatisfy(e -> assertThat(e.enrollmentDate()).isNotNull());
        verify(enrollmentRepository, times(3)).save(any(Enrollment.class));
    }

    @Test
    void enroll_lessThanThreeWhenFewerRemainInThePlan_isAllowed() {
        for (int i = 3; i <= 9; i++) {
            approve(i);
        }

        assertThat(enroll(1L, 2L)).hasSize(2);
    }

    @Test
    void enroll_addingToExistingEnrollments_countsBoth() {
        current.add(enrollment(50, student, sections.get(0), null));
        current.add(enrollment(51, student, sections.get(1), null));

        assertThat(enroll(3L)).hasSize(1);
    }

    // ------------------------------------------------------------------ rejections

    @Test
    void enroll_studentNotRegular_throwsConflict() {
        student.setStatus(StudentStatus.POSTPONED);

        assertThatThrownBy(() -> enroll(1L, 2L, 3L)).isInstanceOf(ConflictException.class).hasMessageContaining("REGULAR");
    }

    @Test
    void enroll_notMatriculated_throwsConflict() {
        when(matriculationRepository.existsByStudentIdAndPeriodId(1L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> enroll(1L, 2L, 3L)).isInstanceOf(ConflictException.class).hasMessageContaining("matriculado");
    }

    @Test
    void enroll_closedPeriod_throwsConflict() {
        period.setStatus(PeriodStatus.CLOSED);

        assertThatThrownBy(() -> enroll(1L, 2L, 3L)).isInstanceOf(ConflictException.class).hasMessageContaining("cerrado");
    }

    @Test
    void enroll_repeatedSectionInTheRequest_throwsBadRequest() {
        assertThatThrownBy(() -> enroll(1L, 1L, 2L)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void enroll_unknownSection_throwsNotFound() {
        assertThatThrownBy(() -> enroll(1L, 2L, 99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void enroll_sectionOfAnotherPeriod_throwsBadRequest() {
        sections.get(2).setPeriod(period(2, PeriodStatus.OPEN));

        assertThatThrownBy(() -> enroll(1L, 2L, 3L)).isInstanceOf(BadRequestException.class).hasMessageContaining("período");
    }

    @Test
    void enroll_subjectOfAnotherPlan_throwsBadRequest() {
        subjects.get(2).setStudyPlan(plan(2, career(2, CareerStatus.ACTIVE), StudyPlanStatus.CURRENT));

        assertThatThrownBy(() -> enroll(1L, 2L, 3L)).isInstanceOf(BadRequestException.class).hasMessageContaining("plan");
    }

    @Test
    void enroll_alreadyApprovedSubject_throwsConflict() {
        approve(1);

        assertThatThrownBy(() -> enroll(1L, 2L, 3L)).isInstanceOf(ConflictException.class).hasMessageContaining("aprobó");
    }

    @Test
    void enroll_subjectAlreadyEnrolledInThePeriod_throwsConflict() {
        current.add(enrollment(50, student, sections.get(0), null));

        assertThatThrownBy(() -> enroll(1L, 2L, 3L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void enroll_missingPrerequisite_throwsBadRequest() {
        assertThatThrownBy(() -> enroll(9L, 2L, 3L)).isInstanceOf(BadRequestException.class).hasMessageContaining("TAP101");
    }

    @Test
    void enroll_sectionWithoutSeats_throwsConflict() {
        when(enrollmentRepository.countBySectionId(2L)).thenReturn(30L);

        assertThatThrownBy(() -> enroll(1L, 2L, 3L)).isInstanceOf(ConflictException.class).hasMessageContaining("cupos");
    }

    @Test
    void enroll_moreThanSix_throwsBadRequest() {
        assertThatThrownBy(() -> enroll(1L, 2L, 3L, 4L, 5L, 6L, 7L)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void enroll_lessThanThree_throwsBadRequest() {
        assertThatThrownBy(() -> enroll(1L, 2L)).isInstanceOf(BadRequestException.class).hasMessageContaining("al menos 3");
    }

    @Test
    void enroll_scheduleConflict_throwsConflict() {
        sections.get(1).setBlocks(new java.util.HashSet<>(List.of("L1", "M2")));

        assertThatThrownBy(() -> enroll(1L, 2L, 3L)).isInstanceOf(ConflictException.class).hasMessageContaining("choque");
    }

    @Test
    void enroll_higherSemesterWhileLowerIsAvailable_throwsBadRequest() {
        approve(1);

        assertThatThrownBy(() -> enroll(9L, 2L, 3L)).isInstanceOf(BadRequestException.class).hasMessageContaining("semestre");
    }

    // ------------------------------------------------------------------ queries and cancellation

    @Test
    void findAvailableSections_excludesApprovedEnrolledAndMissingPrerequisites() {
        current.add(enrollment(50, student, sections.get(1), null));

        List<SectionResponse> available = service.findAvailableSections(1L, 1L);

        // Section 1..8 except section 2 (already enrolled); section 9 needs TAP101.
        assertThat(available).extracting(SectionResponse::subjectCode)
                .containsExactly("TAP101", "TAP103", "TAP104", "TAP105", "TAP106", "TAP107", "TAP108");
    }

    @Test
    void queries_returnEnrollments() {
        Enrollment enrollment = enrollment(50, student, sections.get(0), null);
        when(enrollmentRepository.findByStudentId(1L)).thenReturn(List.of(enrollment));
        when(enrollmentRepository.findBySectionId(1L)).thenReturn(List.of(enrollment));
        when(enrollmentRepository.findBySectionPeriodId(1L)).thenReturn(List.of(enrollment));
        when(sectionRepository.existsById(1L)).thenReturn(true);
        current.add(enrollment);

        assertThat(service.findByStudent(1L, null)).hasSize(1);
        assertThat(service.findByStudent(1L, 1L)).hasSize(1);
        assertThat(service.findBySection(1L)).hasSize(1);
        assertThat(service.findByPeriod(1L)).hasSize(1);
    }

    @Test
    void findBySection_unknownSection_throwsNotFound() {
        assertThatThrownBy(() -> service.findBySection(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void cancel_withoutGrade_deletesTheEnrollment() {
        Enrollment enrollment = enrollment(50, student, sections.get(0), null);
        when(enrollmentRepository.findById(50L)).thenReturn(Optional.of(enrollment));

        service.cancel(50L);

        verify(enrollmentRepository).delete(enrollment);
    }

    @Test
    void cancel_withGrade_throwsConflict() {
        when(enrollmentRepository.findById(50L)).thenReturn(Optional.of(enrollment(50, student, sections.get(0), 5.0)));

        assertThatThrownBy(() -> service.cancel(50L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void cancel_inClosedPeriod_throwsConflict() {
        period.setStatus(PeriodStatus.CLOSED);
        when(enrollmentRepository.findById(50L)).thenReturn(Optional.of(enrollment(50, student, sections.get(0), null)));

        assertThatThrownBy(() -> service.cancel(50L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void getEnrollment_unknown_throwsNotFound() {
        when(enrollmentRepository.findById(anyLong())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getEnrollment(1L)).isInstanceOf(NotFoundException.class);
    }
}
