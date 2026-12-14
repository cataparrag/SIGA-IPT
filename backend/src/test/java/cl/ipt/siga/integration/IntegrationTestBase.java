package cl.ipt.siga.integration;

import cl.ipt.siga.model.*;
import cl.ipt.siga.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * Starts the whole application (controllers, security, services, JPA) against an
 * in-memory H2 database. Every test runs inside a transaction that is rolled back
 * at the end, so each one starts from the same data.
 *
 * Data: career 10450 with a current plan, six 1st-semester subjects and PRG201
 * (2nd semester, requires PRG101); period 2027-1 OPEN with one section per subject
 * and no schedule conflicts between them; teachers Ana and Luis; students Pedro and
 * María, both REGULAR and matriculated in 2027-1.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
abstract class IntegrationTestBase {

    @Autowired WebApplicationContext context;
    @Autowired CareerRepository careerRepository;
    @Autowired StudyPlanRepository studyPlanRepository;
    @Autowired SubjectRepository subjectRepository;
    @Autowired TeacherRepository teacherRepository;
    @Autowired StudentRepository studentRepository;
    @Autowired AcademicPeriodRepository periodRepository;
    @Autowired SectionRepository sectionRepository;
    @Autowired MatriculationRepository matriculationRepository;
    @Autowired EnrollmentRepository enrollmentRepository;
    @Autowired AcademicRecordRepository academicRecordRepository;

    protected MockMvc mockMvc;
    protected StudyPlan plan;
    protected AcademicPeriod period;
    protected Teacher ana;
    protected Teacher luis;
    protected Student pedro;
    protected Student maria;
    /** Sections of 2027-1 by subject code. */
    protected final Map<String, Section> sections = new LinkedHashMap<>();
    protected final Map<String, Subject> subjects = new LinkedHashMap<>();

    @BeforeEach
    void createData() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

        Career career = new Career();
        career.setCode("10450");
        career.setName("Técnico en Análisis y Programación");
        career.setDescription("Carrera de prueba");
        career.setStatus(CareerStatus.ACTIVE);
        careerRepository.save(career);

        plan = new StudyPlan();
        plan.setIdentifier("2021.3");
        plan.setCareer(career);
        plan.setStatus(StudyPlanStatus.CURRENT);
        studyPlanRepository.save(plan);

        for (String code : new String[]{"ALG101", "PRG101", "MAT101", "FIS101", "COM101", "ING101"}) {
            subjects.put(code, subject(code, 1));
        }
        subjects.put("PRG201", subject("PRG201", 2, subjects.get("PRG101")));

        period = new AcademicPeriod();
        period.setYear(2027);
        period.setSemester(1);
        period.setStatus(PeriodStatus.OPEN);
        periodRepository.save(period);

        ana = teacher("11111111-1", "Ana Rojas", "ana.rojas@ipt.cl");
        luis = teacher("12222222-2", "Luis Pérez", "luis.perez@ipt.cl");

        section("ALG101", ana, "L1", "W1");
        section("PRG101", ana, "L2", "W2");
        section("MAT101", ana, "L3", "W3");
        section("FIS101", luis, "M1", "J1");
        section("COM101", luis, "M2", "J2");
        section("ING101", luis, "M3", "J3");
        section("PRG201", ana, "V1", "V2");

        pedro = student("21111111-1", "Pedro Soto", "pedro.soto@ipt.cl");
        maria = student("22222222-2", "María González", "maria.gonzalez@ipt.cl");
    }

    // ---------------------------------------------------------------- users (fake Keycloak tokens)

    protected RequestPostProcessor asStudent(Student student) {
        return jwt().jwt(token -> token.claim("email", student.getEmail()))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));
    }

    protected RequestPostProcessor asTeacher(Teacher teacher) {
        return jwt().jwt(token -> token.claim("email", teacher.getEmail()))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));
    }

    protected RequestPostProcessor asAdmin() {
        return jwt().jwt(token -> token.claim("email", "admin@ipt.cl"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    // ---------------------------------------------------------------- data helpers

    protected Enrollment enroll(Student student, String subjectCode, Double grade) {
        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setSection(sections.get(subjectCode));
        enrollment.setEnrollmentDate(LocalDateTime.now());
        enrollment.setFinalGrade(grade);
        enrollment.setResult(grade == null ? null : EnrollmentResult.fromGrade(grade));
        return enrollmentRepository.save(enrollment);
    }

    /** A record from an earlier period (2026-2). */
    protected void pastRecord(Student student, String subjectCode, EnrollmentResult result) {
        Subject subject = subjects.get(subjectCode);
        AcademicRecord record = new AcademicRecord();
        record.setStudent(student);
        record.setSubject(subject);
        record.setSubjectCode(subject.getCode());
        record.setSubjectName(subject.getName());
        record.setSubjectSemester(subject.getSemester());
        record.setSct(subject.getSct());
        record.setPeriodCode("2026-2");
        record.setFinalGrade(result == EnrollmentResult.APPROVED ? 5.0 : 3.0);
        record.setResult(result);
        academicRecordRepository.save(record);
    }

    protected Long sectionId(String subjectCode) {
        return sections.get(subjectCode).getId();
    }

    private Subject subject(String code, int semester, Subject... prerequisites) {
        Subject subject = new Subject();
        subject.setCode(code);
        subject.setName("Asignatura " + code);
        subject.setSemester(semester);
        subject.setTheoryHours(2);
        subject.setExerciseHours(2);
        subject.setLabHours(0);
        subject.setSct(5);
        subject.setStudyPlan(plan);
        subject.setPrerequisites(new HashSet<>(Arrays.asList(prerequisites)));
        return subjectRepository.save(subject);
    }

    private Teacher teacher(String run, String name, String email) {
        Teacher teacher = new Teacher();
        teacher.setRun(run);
        teacher.setFullName(name);
        teacher.setEmail(email);
        teacher.setProfessionalTitle("Ingeniero/a");
        teacher.setAcademicDegree("Magíster");
        teacher.setStatus(TeacherStatus.ACTIVE);
        return teacherRepository.save(teacher);
    }

    private void section(String subjectCode, Teacher teacher, String... blocks) {
        Section section = new Section();
        section.setSubject(subjects.get(subjectCode));
        section.setPeriod(period);
        section.setTeacher(teacher);
        section.setCapacity(30);
        section.setBlocks(new HashSet<>(Arrays.asList(blocks)));
        sections.put(subjectCode, sectionRepository.save(section));
    }

    private Student student(String run, String name, String email) {
        Student student = new Student();
        student.setRun(run);
        student.setFullName(name);
        student.setEmail(email);
        student.setCareer(plan.getCareer());
        student.setStudyPlan(plan);
        student.setStatus(StudentStatus.REGULAR);
        studentRepository.save(student);

        Matriculation matriculation = new Matriculation();
        matriculation.setStudent(student);
        matriculation.setPeriod(period);
        matriculation.setRegisteredAt(LocalDate.of(2027, 3, 1));
        matriculationRepository.save(matriculation);
        return student;
    }
}
