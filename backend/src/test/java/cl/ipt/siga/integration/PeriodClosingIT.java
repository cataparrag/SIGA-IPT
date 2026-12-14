package cl.ipt.siga.integration;

import cl.ipt.siga.model.EnrollmentResult;
import cl.ipt.siga.model.PeriodStatus;
import cl.ipt.siga.model.StudentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Process 3: the administrator closes the academic period (E7). POST /api/periods/{id}/close */
class PeriodClosingIT extends IntegrationTestBase {

    private ResultActions close(Long periodId) throws Exception {
        return mockMvc.perform(post("/api/periods/" + periodId + "/close").with(asAdmin()));
    }

    // ------------------------------------------------------------------ success

    @Test
    void closingMovesGradesToTheAcademicRecordAndClosesThePeriod() throws Exception {
        enroll(pedro, "ALG101", 6.0);
        enroll(pedro, "PRG101", 5.0);
        enroll(pedro, "MAT101", 3.5);

        close(period.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodCode").value("2027-1"))
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.recordsCreated").value(3));

        assertThat(academicRecordRepository.findByStudentId(pedro.getId())).hasSize(3);
        assertThat(periodRepository.findById(period.getId()).orElseThrow().getStatus()).isEqualTo(PeriodStatus.CLOSED);
        assertThat(studentRepository.findById(pedro.getId()).orElseThrow().getStatus()).isEqualTo(StudentStatus.REGULAR);
    }

    @Test
    void failingTheSameSubjectForTheSecondTimeEliminatesTheStudent() throws Exception {
        pastRecord(pedro, "ALG101", EnrollmentResult.FAILED);
        enroll(pedro, "ALG101", 2.0);
        enroll(pedro, "PRG101", 5.0);
        enroll(pedro, "MAT101", 5.0);

        close(period.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eliminatedStudents[0]").value(pedro.getRun()));

        assertThat(studentRepository.findById(pedro.getId()).orElseThrow().getStatus()).isEqualTo(StudentStatus.ELIMINATED);
    }

    @Test
    void approvingTheWholePlanGraduatesTheStudent() throws Exception {
        for (String code : new String[]{"ALG101", "PRG101", "MAT101", "FIS101", "COM101", "ING101"}) {
            pastRecord(maria, code, EnrollmentResult.APPROVED);
        }
        enroll(maria, "PRG201", 6.5);

        close(period.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.graduatedStudents[0]").value(maria.getRun()));

        assertThat(studentRepository.findById(maria.getId()).orElseThrow().getStatus()).isEqualTo(StudentStatus.GRADUATED);
    }

    // ------------------------------------------------------------------ rejections

    @Test
    void periodWithPendingGradesCannotBeClosed() throws Exception {
        enroll(pedro, "ALG101", null);
        enroll(pedro, "PRG101", 5.0);
        enroll(pedro, "MAT101", 5.0);

        close(period.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("ALG101 (1 sin nota)")));

        assertThat(academicRecordRepository.findByStudentId(pedro.getId())).isEmpty();
        assertThat(periodRepository.findById(period.getId()).orElseThrow().getStatus()).isEqualTo(PeriodStatus.OPEN);
    }

    @Test
    void closedPeriodCannotBeClosedAgain() throws Exception {
        period.setStatus(PeriodStatus.CLOSED);
        periodRepository.save(period);

        close(period.getId()).andExpect(status().isConflict());
    }

    @Test
    void unknownPeriodReturnsNotFound() throws Exception {
        close(999_999L).andExpect(status().isNotFound());
    }
}
