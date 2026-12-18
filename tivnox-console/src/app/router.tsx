import { createBrowserRouter, Navigate } from "react-router";
import { AccountPage } from "../features/account/AccountPage";
import { ForgotPage } from "../features/auth/ForgotPage";
import { LoginPage } from "../features/auth/LoginPage";
import { RequireAuth } from "../features/auth/session";
import { TokenPasswordPage } from "../features/auth/TokenPasswordPage";
import { AuditPage } from "../features/audit/AuditPage";
import { PlatformPage } from "../features/platform/PlatformPage";
import { StaffPage } from "../features/staff/StaffPage";
import { MasterPage } from "../features/stations/MasterPage";
import { Shell } from "./Shell";

export const router = createBrowserRouter([
  { path: "/login", element: <LoginPage /> },
  { path: "/forgot", element: <ForgotPage /> },
  { path: "/reset", element: <TokenPasswordPage mode="reset" /> },
  { path: "/invite", element: <TokenPasswordPage mode="invite" /> },
  {
    path: "/",
    element: (
      <RequireAuth>
        <Shell />
      </RequireAuth>
    ),
    children: [
      { index: true, element: <MasterPage /> },
      { path: "staff", element: <StaffPage /> },
      { path: "audit", element: <AuditPage /> },
      { path: "account", element: <AccountPage /> },
      { path: "platform", element: <PlatformPage /> },
    ],
  },
  { path: "*", element: <Navigate to="/" replace /> },
]);
