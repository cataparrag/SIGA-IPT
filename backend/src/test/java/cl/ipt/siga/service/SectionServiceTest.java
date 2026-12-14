package cl.ipt.siga.service;

import cl.ipt.siga.dto.SectionRequest;
import cl.ipt.siga.dto.SectionResponse;
import cl.ipt.siga.dto.SectionUpdateRequest;
import cl.ipt.siga.exception.BadRequestException;
import cl.ipt.siga.exception.ConflictException;
import cl.ipt.siga.exception.NotFoundException;
import cl.ipt.siga.model.*;
import cl.ipt.siga.repository.EnrollmentRepository;
import cl.ipt.siga.repository.SectionRepository;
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

import static cl.ipt.siga.service.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SectionServiceTest {

    @Mock SectionRepository sectionRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock SubjectService subjectService;
    @Mock AcademicPeriodService periodService;
    @Mock TeacherService teacherService;
    @InjectMocks SectionService service;

    private final StudyPlan plan = plan(1, career(1, CareerStatus.ACTIVE), StudyPlanStatus.CURRENT);
    /** TEL 2-2-2 = 6 hours = 3 blocks. */
    private final Subject tap101 = subject(1, plan, "TAP101", 1, 2, 2, 2, 6);
    private AcademicPeriod period;
    private Teacher teacher;

    @BeforeEach
    void setUp() {
        period = period(1, PeriodStatus.OPEN);
        teacher = teacher(1, TeacherStatus.ACTIVE);
        when(subjectService.getSubject(1L)).thenReturn(tap101);
        when(periodService.getPeriod(1L)).thenReturn(period);
        when(teacherService.getTeacher(1L)).thenReturn(teacher);
        when(sectionRepository.save(any(Section.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static SectionRequest request(int capacity, String... blocks) {
        return new SectionRequest(1L, 1L, 1L, capacity, List.of(blocks));
    }

    @Test
    void create_validSection_normalizesAndSortsTheBlocks() {
        SectionResponse response = service.create(request(30, "v1", "L1", "W1"));

        assertThat(response.blocks()).containsExactly("L1", "W1", "V1");
        assertThat(response.availableSeats()).isEqualTo(30);
    }

    @Test
    void create_inClosedPeriod_throwsConflict() {
        period.setStatus(PeriodStatus.CLOSED);

        assertThatThrownBy(() -> service.create(request(30, "L1", "W1", "V1"))).isInstanceOf(ConflictException.class);
    }

    @Test
    void create_secondSectionOfTheSubjectInThePeriod_throwsConflict() {
        when(sectionRepository.existsBySubjectIdAndPeriodId(1L, 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.create(request(30, "L1", "W1", "V1"))).isInstanceOf(ConflictException.class);
    }

    @Test
    void create_capacityOutOfRange_throwsBadRequest() {
        assertThatThrownBy(() -> service.create(request(0, "L1", "W1", "V1"))).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.create(request(61, "L1", "W1", "V1"))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void create_withoutBlocks_throwsBadRequest() {
        assertThatThrownBy(() -> service.create(request(30))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void create_invalidDayOrModule_throwsBadRequest() {
        assertThatThrownBy(() -> service.create(request(30, "X1", "W1", "V1"))).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.create(request(30, "L7", "W1", "V1"))).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.create(request(30, "L12", "W1", "V1"))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void create_duplicatedBlock_throwsBadRequest() {
        assertThatThrownBy(() -> service.create(request(30, "L1", "l1", "W1")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("duplicado");
    }

    @Test
    void create_wrongNumberOfBlocks_throwsBadRequest() {
        assertThatThrownBy(() -> service.create(request(30, "L1", "W1")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("3 bloques");
    }

    @Test
    void create_subjectWithOddHours_throwsBadRequest() {
        tap101.setLabHours(1); // 2-2-1 = 5 hours

        assertThatThrownBy(() -> service.create(request(30, "L1", "W1", "V1"))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void create_inactiveTeacher_throwsConflict() {
        teacher.setStatus(TeacherStatus.INACTIVE);

        assertThatThrownBy(() -> service.create(request(30, "L1", "W1", "V1"))).isInstanceOf(ConflictException.class);
    }

    @Test
    void create_teacherScheduleConflict_throwsConflict() {
        Section other = section(5, subject(2, plan, "TAP102", 1), period, teacher, 30, "L1", "M1");
        when(sectionRepository.findByTeacherIdAndPeriodId(1L, 1L)).thenReturn(List.of(other));

        assertThatThrownBy(() -> service.create(request(30, "L1", "W1", "V1")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("L1");
    }

    @Test
    void update_ignoresTheSectionItselfWhenCheckingTheTeacherSchedule() {
        Section section = section(5, tap101, period, teacher, 30, "L1", "W1", "V1");
        when(sectionRepository.findById(5L)).thenReturn(Optional.of(section));
        when(sectionRepository.findByTeacherIdAndPeriodId(1L, 1L)).thenReturn(List.of(section));
        when(enrollmentRepository.countBySectionId(5L)).thenReturn(10L);

        SectionResponse response = service.update(5L, new SectionUpdateRequest(1L, 40, List.of("L1", "W1", "V2")));

        assertThat(response.capacity()).isEqualTo(40);
        assertThat(response.enrolledCount()).isEqualTo(10);
        assertThat(response.blocks()).containsExactly("L1", "W1", "V2");
    }

    @Test
    void update_capacityBelowEnrolledStudents_throwsConflict() {
        Section section = section(5, tap101, period, teacher, 30, "L1", "W1", "V1");
        when(sectionRepository.findById(5L)).thenReturn(Optional.of(section));
        when(enrollmentRepository.countBySectionId(5L)).thenReturn(20L);

        assertThatThrownBy(() -> service.update(5L, new SectionUpdateRequest(1L, 10, List.of("L1", "W1", "V1"))))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void queries_returnSectionsWithTheirSeats() {
        Section section = section(5, tap101, period, teacher, 30, "L1", "W1", "V1");
        when(sectionRepository.findByPeriodId(1L)).thenReturn(List.of(section));
        when(sectionRepository.findByTeacherId(1L)).thenReturn(List.of(section));
        when(sectionRepository.findById(5L)).thenReturn(Optional.of(section));
        when(enrollmentRepository.countBySectionId(5L)).thenReturn(30L);

        assertThat(service.findByPeriod(1L)).hasSize(1);
        assertThat(service.findByTeacher(1L)).hasSize(1);
        assertThat(service.findById(5L).availableSeats()).isZero();
    }

    @Test
    void findById_unknownSection_throwsNotFound() {
        assertThatThrownBy(() -> service.findById(9L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void delete_withoutEnrollments_deletesIt() {
        Section section = section(5, tap101, period, teacher, 30, "L1", "W1", "V1");
        when(sectionRepository.findById(5L)).thenReturn(Optional.of(section));

        service.delete(5L);

        verify(sectionRepository).delete(section);
    }

    @Test
    void delete_withEnrollments_throwsConflict() {
        when(sectionRepository.findById(5L)).thenReturn(Optional.of(section(5, tap101, period, teacher, 30, "L1")));
        when(enrollmentRepository.existsBySectionId(5L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(5L)).isInstanceOf(ConflictException.class);
    }
}
