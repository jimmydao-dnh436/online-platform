/** Shown in place of a feature that cannot work offline: nothing of it is stored on the device. */
const NeedsConnection = ({ what }: { what: string }) => (
  <p role="status" className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950">
    {what} need a connection. Connect to the internet to see them.
  </p>
);

export default NeedsConnection;
