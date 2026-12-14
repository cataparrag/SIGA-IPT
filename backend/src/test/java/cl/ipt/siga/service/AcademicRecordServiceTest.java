package cl.ipt.siga.service;

import cl.ipt.siga.dto.AcademicRecordResponse;
import cl.ipt.siga.model.*;
import cl.ipt.siga.repository.AcademicRecordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static cl.ipt.siga.service.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcademicRecordServiceTest {

    @Mock AcademicRecordRepository academicRecordRepository;
    @Mock StudentService studentService;
    @InjectMocks AcademicRecordService service;

    @Test
    void findByStudent_sortsByPeriodThenSemesterThenCode() {
        StudyPlan plan = plan(1, career(1, CareerStatus.ACTIVE), StudyPlanStatus.CURRENT);
        Student student = student(1, plan, StudentStatus.REGULAR);
        Subject tap101 = subject(1, plan, "TAP101", 1);
        Subject tap102 = subject(2, plan, "TAP102", 1);
        Subject tap201 = subject(3, plan, "TAP201", 2);
        when(studentService.getStudent(1L)).thenReturn(student);
        when(academicRecordRepository.findByStudentId(1L)).thenReturn(List.of(
                record(1, student, tap201, "2027-2", EnrollmentResult.APPROVED),
                record(2, student, tap102, "2027-1", EnrollmentResult.FAILED),
                record(3, student, tap101, "2027-1", EnrollmentResult.APPROVED)));

        assertThat(service.findByStudent(1L))
                .extracting(AcademicRecordResponse::subjectCode)
                .containsExactly("TAP101", "TAP102", "TAP201");
    }
}
