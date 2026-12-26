import * as Dialog from "@radix-ui/react-dialog";
import type { ReactNode } from "react";
import { t } from "../lib/strings";

export function ConfirmDialog({
  open,
  title,
  body,
  confirmLabel,
  onConfirm,
  onOpenChange,
  confirmDisabled,
  children,
}: {
  open: boolean;
  title: string;
  body: string;
  confirmLabel: string;
  onConfirm: () => void;
  onOpenChange: (open: boolean) => void;
  confirmDisabled?: boolean;
  children?: ReactNode;
}) {
  return (
    <Dialog.Root open={open} onOpenChange={onOpenChange}>
      <Dialog.Portal>
        <Dialog.Overlay className="fixed inset-0 z-40 bg-black/50" />
        <Dialog.Content className="sheet fixed left-1/2 top-1/2 z-50 w-[min(440px,calc(100%-24px))] -translate-x-1/2 -translate-y-1/2 rounded-2xl p-6">
          <Dialog.Title className="text-lg">{title}</Dialog.Title>
          <Dialog.Description className="muted mt-2 text-sm">{body}</Dialog.Description>
          {children}
          <div className="mt-6 flex justify-end gap-2">
            <Dialog.Close className="btn secondary" type="button">
              {t.cancel}
            </Dialog.Close>
            <button className="btn" type="button" disabled={confirmDisabled} onClick={onConfirm}>
              {confirmLabel}
            </button>
          </div>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
