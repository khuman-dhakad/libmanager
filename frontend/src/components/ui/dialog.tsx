"use client";

import * as React from "react";
import { X } from "lucide-react";
import { cn } from "@/lib/utils";

interface NativeDialogProps {
  open: boolean;
  onClose: () => void;
  title: string;
  description?: string;
  children: React.ReactNode;
  size?: "md" | "lg" | "xl" | "drawer";
}

/**
 * Accessible modal / slide-over drawer built on native `<dialog>` with `showModal()`.
 * Omits redundant `role="dialog"` / `aria-modal`, resets `returnValue` on close,
 * and supports pointer-bounds light-dismiss fallback where `closedBy` is absent.
 */
export function NativeDialog({
  open,
  onClose,
  title,
  description,
  children,
  size = "lg",
}: NativeDialogProps) {
  const dialogRef = React.useRef<HTMLDialogElement>(null);
  const titleId = React.useId();
  const descId = React.useId();
  const pressedOutsideRef = React.useRef(false);
  const onCloseRef = React.useRef(onClose);
  React.useEffect(() => {
    onCloseRef.current = onClose;
  }, [onClose]);

  React.useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;

    if (open && !dialog.open) {
      dialog.showModal();
    } else if (!open && dialog.open) {
      dialog.close();
    }
  }, [open]);

  React.useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;

    const handleClose = () => {
      dialog.returnValue = "";
      onCloseRef.current();
    };

    const isOutside = (e: PointerEvent) => {
      const r = dialog.getBoundingClientRect();
      return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom;
    };

    const handlePointerDown = (e: PointerEvent) => {
      pressedOutsideRef.current = isOutside(e);
    };

    const handlePointerUp = (e: PointerEvent) => {
      if (pressedOutsideRef.current && isOutside(e)) {
        dialog.close();
      }
      pressedOutsideRef.current = false;
    };

    dialog.addEventListener("close", handleClose);
    dialog.addEventListener("pointerdown", handlePointerDown);
    dialog.addEventListener("pointerup", handlePointerUp);
    return () => {
      dialog.removeEventListener("close", handleClose);
      dialog.removeEventListener("pointerdown", handlePointerDown);
      dialog.removeEventListener("pointerup", handlePointerUp);
    };
  }, []);

  const sizeClass =
    size === "drawer"
      ? "ml-auto mr-0 my-0 h-dvh max-h-dvh w-full max-w-xl rounded-none sm:rounded-l-2xl"
      : size === "xl"
        ? "m-auto w-[min(94vw,54rem)] max-h-[90dvh] rounded-2xl"
        : size === "md"
          ? "m-auto w-[min(94vw,30rem)] max-h-[90dvh] rounded-2xl"
          : "m-auto w-[min(94vw,42rem)] max-h-[90dvh] rounded-2xl";

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      aria-describedby={description ? descId : undefined}
      {...({ closedby: "any" } as Record<string, string>)}
      className={cn(
        "border border-slate-200 bg-white p-0 text-slate-900 shadow-2xl open:flex open:flex-col",
        sizeClass
      )}
    >
      <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-5 py-4">
        <div>
          <h1 id={titleId} className="text-lg font-semibold text-slate-900">
            {title}
          </h1>
          {description ? (
            <p id={descId} className="mt-0.5 text-sm text-slate-500">
              {description}
            </p>
          ) : null}
        </div>
        <button
          type="button"
          onClick={() => dialogRef.current?.close()}
          aria-label="Close dialog"
          className="inline-flex h-10 w-10 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-100 hover:text-slate-900 cursor-pointer"
        >
          <X className="h-5 w-5" />
        </button>
      </div>
      <div className="flex-1 overflow-y-auto p-5">{open ? children : null}</div>
    </dialog>
  );
}
