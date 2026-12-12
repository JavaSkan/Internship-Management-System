package Internship.Management.System.application.submission;

import Internship.Management.System.account.UserType;
import Internship.Management.System.application.ApplicationException;

public final class ActiveStudentCheck extends SubmissionCheck {
    public ActiveStudentCheck(SubmissionCheck next) {
        super(next);
    }

    @Override
    protected void check(SubmissionRequest request) {
        var student = request.student();
        if (student == null || student.type() != UserType.STUDENT || !student.active() || student.universityId() == null) {
            throw new ApplicationException(ApplicationException.Kind.FORBIDDEN,
                    "Only an active student linked to a university can apply.");
        }
    }
}
