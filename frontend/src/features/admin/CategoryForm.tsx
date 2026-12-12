import { useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import { createCategory, type CategoryStatus } from "../../services/adminService";
import { adminErrorMessage } from "./format";
import { FIELD_CLASS } from "./styles";

/** Create form for POST /categories/add. Empty description is sent as null (the server allows it). */
const CategoryForm = ({ onCreated }: { onCreated: (title: string) => void }) => {
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [status, setStatus] = useState<CategoryStatus>("PUBLIC");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(undefined);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(undefined);
    try {
      const created = await createCategory({
        title: title.trim(),
        description: description.trim() === "" ? null : description.trim(),
        status,
      });
      setTitle("");
      setDescription("");
      onCreated(created.title);
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit} aria-label="New category" className="space-y-4 rounded-xl border border-gray-200 bg-white p-5">
      <h2 className="text-lg font-semibold text-gray-900">New category</h2>
      <div className="grid gap-4 sm:grid-cols-2">
        <div className="flex flex-col gap-1">
          <label htmlFor="cat-title" className="text-sm font-medium text-gray-800">Title</label>
          <input id="cat-title" required maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} className={FIELD_CLASS} />
        </div>
        <div className="flex flex-col gap-1">
          <label htmlFor="cat-status" className="text-sm font-medium text-gray-800">Visibility</label>
          <select id="cat-status" value={status} onChange={(e) => setStatus(e.target.value as CategoryStatus)} className={FIELD_CLASS}>
            <option value="PUBLIC">Public</option>
            <option value="PRIVATE">Private</option>
          </select>
        </div>
      </div>
      <div className="flex flex-col gap-1">
        <label htmlFor="cat-description" className="text-sm font-medium text-gray-800">Description (optional)</label>
        <textarea id="cat-description" rows={3} maxLength={10000} value={description} onChange={(e) => setDescription(e.target.value)} className={FIELD_CLASS} />
      </div>
      {error !== undefined && (
        <p role="alert" className="rounded-lg border border-red-300 bg-red-50 p-3 text-sm text-red-800">
          {adminErrorMessage(error)}
        </p>
      )}
      <Button type="submit" loading={busy} disabled={title.trim() === ""}>Create category</Button>
    </form>
  );
};

export default CategoryForm;
