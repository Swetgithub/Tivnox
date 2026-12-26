import { createBrowserRouter } from "react-router";
import { AccountPage } from "../features/account/AccountPage";
import { ChangePasswordPage } from "../features/auth/ChangePasswordPage";
import { ForgotPage } from "../features/auth/ForgotPage";
import { LoginPage } from "../features/auth/LoginPage";
import { NotFoundPage } from "../features/auth/NotFoundPage";
import { RequireAuth } from "../features/auth/session";
import { TokenPasswordPage } from "../features/auth/TokenPasswordPage";
import { AuditPage } from "../features/audit/AuditPage";
import { AdminsPage } from "../features/platform/AdminsPage";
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
    path: "/change-password",
    element: (
      <RequireAuth>
        <ChangePasswordPage />
      </RequireAuth>
    ),
  },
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
      { path: "platform/admins", element: <AdminsPage /> },
    ],
  },
  { path: "*", element: <NotFoundPage /> },
]);
