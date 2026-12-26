import * as Dialog from "@radix-ui/react-dialog";
import * as Label from "@radix-ui/react-label";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { ApiError, api, messageFor } from "../../lib/api";
import { zodResolver } from "../../lib/form";
import { digitsOnly, pairingCodeError } from "../../lib/pairingCode";
import { nextStationName } from "../../lib/stations";
import { t } from "../../lib/strings";
import type { StationView } from "../../lib/types";

const schema = z
  .object({
    code: z.string().regex(/^\d{6}$/, t.pairingFailed),
    name: z.string().trim().max(80),
    stationId: z.string(),
  })
  .refine((value) => value.stationId.length > 0 || value.name.length > 0, { path: ["name"], message: t.required });

type PairForm = z.infer<typeof schema>;

export function AddStationDialog({
  open,
  onOpenChange,
  stations,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  stations: StationView[];
}) {
  const queryClient = useQueryClient();
  const [done, setDone] = useState(false);
  const empty = stations.filter((station) => station.view_state === "NO_DEVICE");
  const form = useForm<PairForm>({
    defaultValues: { code: "", name: nextStationName(stations.map((station) => station.name)), stationId: "" },
    resolver: zodResolver(schema),
  });
  const mutation = useMutation({
    mutationFn: (values: PairForm) =>
      api.pair(
        values.stationId
          ? { code: values.code, station_id: values.stationId }
          : { code: values.code, name: values.name },
      ),
    onSuccess: async () => {
      setDone(true);
      await queryClient.invalidateQueries({ queryKey: ["stations"] });
    },
    onError: (reason) => {
      if (reason instanceof ApiError) {
        if (reason.fieldErrors.code) {
          form.setError("code", { message: t.pairingCodeInvalid });
        }
        if (reason.fieldErrors.name) {
          form.setError("name", { message: reason.fieldErrors.name });
        }
      }
    },
  });
  const codeValue = form.watch("code");
  const liveCodeError = pairingCodeError(codeValue);

  return (
    <Dialog.Root
      open={open}
      onOpenChange={(next) => {
        setDone(false);
        mutation.reset();
        form.reset({ code: "", name: nextStationName(stations.map((station) => station.name)), stationId: "" });
        onOpenChange(next);
      }}
    >
      <Dialog.Portal>
        <Dialog.Overlay className="fixed inset-0 z-40 bg-black/50" />
        <Dialog.Content className="sheet fixed left-1/2 top-1/2 z-50 w-[min(480px,calc(100%-24px))] -translate-x-1/2 -translate-y-1/2 rounded-2xl p-6">
          <Dialog.Title className="text-lg">{t.addStation}</Dialog.Title>
          <Dialog.Description className="muted mt-1 text-sm">{t.pairStep1}</Dialog.Description>
          {done ? (
            <div className="mt-6">
              <p role="status">{t.paired}</p>
              <Dialog.Close className="btn mt-4" type="button">{t.close}</Dialog.Close>
            </div>
          ) : (
            <form className="mt-4 space-y-4" onSubmit={form.handleSubmit((values) => mutation.mutate(values))}>
              <div className="field">
                <Label.Root htmlFor="pair-code">{t.pairingCode}</Label.Root>
                <input
                  id="pair-code"
                  inputMode="numeric"
                  pattern="[0-9]*"
                  maxLength={6}
                  autoComplete="one-time-code"
                  value={codeValue}
                  onChange={(event) => form.setValue("code", digitsOnly(event.target.value), { shouldValidate: true })}
                  onPaste={(event) => {
                    event.preventDefault();
                    form.setValue("code", digitsOnly(event.clipboardData.getData("text")), { shouldValidate: true });
                  }}
                />
                {liveCodeError || form.formState.errors.code ? (
                  <p className="text-sm" role="alert">{liveCodeError ?? form.formState.errors.code?.message}</p>
                ) : null}
              </div>
              <div className="field">
                <Label.Root htmlFor="pair-name">{t.stationName}</Label.Root>
                <input id="pair-name" maxLength={80} {...form.register("name")} />
              </div>
              {empty.length > 0 ? (
                <div className="field">
                  <Label.Root htmlFor="pair-existing">{t.existingStation}</Label.Root>
                  <select id="pair-existing" {...form.register("stationId")}>
                    <option value="">{t.stationName}</option>
                    {empty.map((station) => (
                      <option key={station.id} value={station.id}>
                        {station.name}
                      </option>
                    ))}
                  </select>
                </div>
              ) : null}
              {mutation.isError ? <p role="alert">{pairError(mutation.error)}</p> : null}
              <div className="flex justify-end gap-2">
                <Dialog.Close className="btn secondary" type="button">
                  {t.cancel}
                </Dialog.Close>
                <button className="btn" type="submit" disabled={mutation.isPending || digitsOnly(codeValue).length !== 6}>
                  {mutation.isPending ? t.pairing : t.pair}
                </button>
              </div>
            </form>
          )}
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}

function pairError(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.code === "NAME_TAKEN") return t.nameTaken;
    if (error.code === "STATION_OCCUPIED") return t.stationOccupied;
    if (error.code === "PAIRING_FAILED") return t.pairingFailed;
    if (error.code === "VALIDATION") return t.validation;
    if (error.status === 429) return t.rateLimited;
  }
  return messageFor(error, t.genericError);
}
