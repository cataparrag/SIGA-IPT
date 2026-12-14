package cl.ipt.siga.integration;

import cl.ipt.siga.model.EnrollmentResult;
import cl.ipt.siga.model.StudentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Arrays;
import java.util.HashSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Process 1: a student enrolls in subjects (E6). POST /api/enrollments */
class EnrollmentIT extends IntegrationTestBase {

    private ResultActions enroll(cl.ipt.siga.model.Student student, String... subjectCodes) throws Exception {
        String ids = Stream.of(subjectCodes).map(code -> String.valueOf(sectionId(code))).collect(Collectors.joining(","));
        String body = "{\"periodId\": " + period.getId() + ", \"sectionIds\": [" + ids + "]}";
        return mockMvc.perform(post("/api/enrollments")
                .with(asStudent(student))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    // ------------------------------------------------------------------ success

    @Test
    void studentEnrollsInThreeSubjects() throws Exception {
        enroll(pedro, "ALG101", "PRG101", "MAT101")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].subjectCode").value("ALG101"))
                .andExpect(jsonPath("$[0].periodCode").value("2027-1"))
                .andExpect(jsonPath("$[0].enrollmentDate").exists());

        assertThat(enrollmentRepository.findByStudentIdAndSectionPeriodId(pedro.getId(), period.getId())).hasSize(3);
    }

    @Test
    void studentEnrollsInTheMaximumOfSixSubjects() throws Exception {
        enroll(pedro, "ALG101", "PRG101", "MAT101", "FIS101", "COM101", "ING101")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(6));

        assertThat(enrollmentRepository.countBySectionId(sectionId("ING101"))).isEqualTo(1);
    }

    @Test
    void studentWithApprovedPrerequisiteEnrollsInTheLastSubjectOfThePlan() throws Exception {
        // María approved the whole first semester, so only PRG201 is left (minimum becomes 1).
        for (String code : new String[]{"ALG101", "PRG101", "MAT101", "FIS101", "COM101", "ING101"}) {
            pastRecord(maria, code, EnrollmentResult.APPROVED);
        }

        enroll(maria, "PRG201")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].subjectCode").value("PRG201"))
                .andExpect(jsonPath("$[0].subjectSemester").value(2));
    }

    // ------------------------------------------------------------------ rejections

    @Test
    void studentWhoIsNotRegularIsRejected() throws Exception {
        pedro.setStatus(StudentStatus.POSTPONED);
        studentRepository.save(pedro);

        enroll(pedro, "ALG101", "PRG101", "MAT101")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("REGULAR")));

        assertThat(enrollmentRepository.existsByStudentId(pedro.getId())).isFalse();
    }

    @Test
    void sectionsWithScheduleConflictAreRejected() throws Exception {
        // FIS101 moves to Monday module 1, the same block as ALG101.
        sections.get("FIS101").setBlocks(new HashSet<>(Arrays.asList("L1", "J1")));
        sectionRepository.save(sections.get("FIS101"));

        enroll(pedro, "ALG101", "PRG101", "FIS101")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("choque de horario")));

        assertThat(enrollmentRepository.existsByStudentId(pedro.getId())).isFalse();
    }

    @Test
    void subjectWithMissingPrerequisiteIsRejected() throws Exception {
        enroll(pedro, "PRG201", "ALG101", "MAT101")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("PRG101")));

        assertThat(enrollmentRepository.existsByStudentId(pedro.getId())).isFalse();
    }
}
