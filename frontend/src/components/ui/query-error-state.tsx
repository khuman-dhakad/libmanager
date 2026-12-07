import { ApiError } from "@/lib/api";
import { Button } from "@/components/ui/button";

export function QueryErrorState({
  error,
  onRetry,
}: {
  error: unknown;
  onRetry: () => void;
}) {
  const message =
    error instanceof ApiError ? error.detail : "Unable to load this data. Please try again.";

  return (
    <div role="alert" className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-800">
      <p className="font-semibold">We couldn&apos;t load this data.</p>
      <p className="mt-1">{message}</p>
      <Button type="button" variant="outline" size="sm" className="mt-3" onClick={onRetry}>
        Try again
      </Button>
    </div>
  );
}
