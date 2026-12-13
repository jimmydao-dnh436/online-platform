import { Link, useNavigate } from "react-router-dom";
import { useToast } from "../../components/ui/useToast";
import { createCourse } from "../../services/instructorService";
import CourseForm, { type CourseFormValues } from "./CourseForm";

const EMPTY_COURSE_VALUES: CourseFormValues = {
  title: "",
  subtitle: "",
  description: "",
  level: "BEGINNER",
  requirements: "",
  thumbnailUrl: "",
  categoryId: "",
};

// Optional text fields are omitted when blank: on create the server treats "" and missing alike,
// but omitting keeps the request body free of empty strings.
const toRequest = (values: CourseFormValues) => ({
  title: values.title,
  level: values.level,
  categoryId: values.categoryId,
  ...(values.subtitle.trim() && { subtitle: values.subtitle }),
  ...(values.description.trim() && { description: values.description }),
  ...(values.requirements.trim() && { requirements: values.requirements }),
  ...(values.thumbnailUrl && { thumbnailUrl: values.thumbnailUrl }),
});

const NewCourse = () => {
  const navigate = useNavigate();
  const toast = useToast();

  const handleSubmit = async (values: CourseFormValues) => {
    // A failure propagates to the form, which shows the field errors.
    const created = await createCourse(toRequest(values));
    toast.show("Course created as a draft.", "success");
    navigate(`/instructor/courses/${created.id}`);
  };

  return (
    <div className="mx-auto max-w-3xl px-4">
      <Link
        to="/instructor"
        className="text-sm text-blue-800 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600"
      >
        Back to my courses
      </Link>
      <h1 className="mt-2 text-3xl font-bold">Create course</h1>
      <p className="mt-1 text-gray-600">
        The course starts as a draft. Add chapters and lessons, then publish it.
      </p>
      <div className="mt-6 rounded-xl border border-gray-200 bg-white p-5">
        <CourseForm
          initial={EMPTY_COURSE_VALUES}
          submitLabel="Create course"
          onSubmit={handleSubmit}
        />
      </div>
    </div>
  );
};

export default NewCourse;
