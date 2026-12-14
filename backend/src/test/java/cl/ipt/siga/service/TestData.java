package cl.ipt.siga.service;

import cl.ipt.siga.model.*;

import java.util.Arrays;
import java.util.HashSet;

/** Builders for the entities used in the unit tests. */
final class TestData {

    private TestData() {
    }

    static Career career(long id, CareerStatus status) {
        Career career = new Career();
        career.setId(id);
        career.setCode("C" + id);
        career.setName("Carrera " + id);
        career.setDescription("Descripción " + id);
        career.setStatus(status);
        return career;
    }

    static StudyPlan plan(long id, Career career, StudyPlanStatus status) {
        StudyPlan plan = new StudyPlan();
        plan.setId(id);
        plan.setIdentifier("2021." + id);
        plan.setCareer(career);
        plan.setStatus(status);
        return plan;
    }

    static Subject subject(long id, StudyPlan plan, String code, int semester, int theory, int exercises, int lab,
                           int sct, Subject... prerequisites) {
        Subject subject = new Subject();
        subject.setId(id);
        subject.setStudyPlan(plan);
        subject.setCode(code);
        subject.setName("Asignatura " + code);
        subject.setSemester(semester);
        subject.setTheoryHours(theory);
        subject.setExerciseHours(exercises);
        subject.setLabHours(lab);
        subject.setSct(sct);
        subject.setPrerequisites(new HashSet<>(Arrays.asList(prerequisites)));
        return subject;
    }

    /** A subject with TEL 2-2-0 (4 hours, 2 blocks) and 5 SCT. */
    static Subject subject(long id, StudyPlan plan, String code, int semester, Subject... prerequisites) {
        return subject(id, plan, code, semester, 2, 2, 0, 5, prerequisites);
    }

    static Student student(long id, StudyPlan plan, StudentStatus status) {
        Student student = new Student();
        student.setId(id);
        student.setRun(id + "111111-1");
        student.setFullName("Estudiante " + id);
        student.setEmail("estudiante" + id + "@ipt.cl");
        student.setCareer(plan.getCareer());
        student.setStudyPlan(plan);
        student.setStatus(status);
        return student;
    }

    static Teacher teacher(long id, TeacherStatus status) {
        Teacher teacher = new Teacher();
        teacher.setId(id);
        teacher.setRun(id + "222222-2");
        teacher.setFullName("Docente " + id);
        teacher.setEmail("docente" + id + "@ipt.cl");
        teacher.setProfessionalTitle("Ingeniero");
        teacher.setAcademicDegree("Magíster");
        teacher.setStatus(status);
        return teacher;
    }

    static AcademicPeriod period(long id, PeriodStatus status) {
        AcademicPeriod period = new AcademicPeriod();
        period.setId(id);
        period.setYear(2027);
        period.setSemester((int) id);
        period.setStatus(status);
        return period;
    }

    static Section section(long id, Subject subject, AcademicPeriod period, Teacher teacher, int capacity,
                           String... blocks) {
        Section section = new Section();
        section.setId(id);
        section.setSubject(subject);
        section.setPeriod(period);
        section.setTeacher(teacher);
        section.setCapacity(capacity);
        section.setBlocks(new HashSet<>(Arrays.asList(blocks)));
        return section;
    }

    static Enrollment enrollment(long id, Student student, Section section, Double grade) {
        Enrollment enrollment = new Enrollment();
        enrollment.setId(id);
        enrollment.setStudent(student);
        enrollment.setSection(section);
        enrollment.setEnrollmentDate(java.time.LocalDateTime.of(2027, 3, 1, 10, 0));
        enrollment.setFinalGrade(grade);
        enrollment.setResult(grade == null ? null : EnrollmentResult.fromGrade(grade));
        return enrollment;
    }

    static AcademicRecord record(long id, Student student, Subject subject, String periodCode, EnrollmentResult result) {
        AcademicRecord record = new AcademicRecord();
        record.setId(id);
        record.setStudent(student);
        record.setSubject(subject);
        record.setSubjectCode(subject.getCode());
        record.setSubjectName(subject.getName());
        record.setSubjectSemester(subject.getSemester());
        record.setSct(subject.getSct());
        record.setPeriodCode(periodCode);
        record.setFinalGrade(result == EnrollmentResult.APPROVED ? 5.0 : 3.0);
        record.setResult(result);
        return record;
    }
}
