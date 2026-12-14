package cl.ipt.siga.integration;

import cl.ipt.siga.model.Enrollment;
import cl.ipt.siga.model.EnrollmentResult;
import cl.ipt.siga.model.PeriodStatus;
import cl.ipt.siga.model.Teacher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Process 2: a teacher registers final grades (E7). PUT /api/enrollments/{id}/grade */
class GradeIT extends IntegrationTestBase {

    /** Pedro's enrollment in ALG101, whose teacher is Ana. */
    private Enrollment algebra;

    @BeforeEach
    void enrollPedro() {
        algebra = enroll(pedro, "ALG101", null);
        enroll(pedro, "PRG101", null);
        enroll(pedro, "MAT101", null);
    }

    private ResultActions grade(Teacher teacher, String grade) throws Exception {
        return mockMvc.perform(put("/api/enrollments/" + algebra.getId() + "/grade")
                .with(asTeacher(teacher))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"finalGrade\": " + grade + "}"));
    }

    // ------------------------------------------------------------------ success

    @Test
    void gradeOfFourOrMoreIsApproved() throws Exception {
        grade(ana, "5.5")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finalGrade").value(5.5))
                .andExpect(jsonPath("$.result").value("APPROVED"));

        assertThat(enrollmentRepository.findById(algebra.getId()).orElseThrow().getResult())
                .isEqualTo(EnrollmentResult.APPROVED);
    }

    @Test
    void gradeBelowFourIsFailed() throws Exception {
        grade(ana, "3.9")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("FAILED"));
    }

    @Test
    void teacherCanModifyAGradeWhileThePeriodIsOpen() throws Exception {
        grade(ana, "3.0").andExpect(status().isOk());

        grade(ana, "6.0")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finalGrade").value(6.0))
                .andExpect(jsonPath("$.result").value("APPROVED"));

        assertThat(enrollmentRepository.findById(algebra.getId()).orElseThrow().getFinalGrade()).isEqualTo(6.0);
    }

    // ------------------------------------------------------------------ rejections

    @Test
    void teacherOfAnotherSectionIsForbidden() throws Exception {
        grade(luis, "5.0").andExpect(status().isForbidden());

        assertThat(enrollmentRepository.findById(algebra.getId()).orElseThrow().getFinalGrade()).isNull();
    }

    @Test
    void gradeOutOfRangeIsRejected() throws Exception {
        grade(ana, "7.5")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("1,0 y 7,0")));
    }

    @Test
    void gradeInClosedPeriodIsRejected() throws Exception {
        period.setStatus(PeriodStatus.CLOSED);
        periodRepository.save(period);

        grade(ana, "5.0").andExpect(status().isConflict());

        assertThat(enrollmentRepository.findById(algebra.getId()).orElseThrow().getFinalGrade()).isNull();
    }
}
