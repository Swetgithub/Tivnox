import { createBrowserRouter, Navigate } from "react-router";
import { AccountPage } from "../features/account/AccountPage";
import { LoginPage } from "../features/auth/LoginPage";
import { RequireAuth } from "../features/auth/session";
import { AuditPage } from "../features/audit/AuditPage";
import { StaffPage } from "../features/staff/StaffPage";
import { MasterPage } from "../features/stations/MasterPage";
import { Shell } from "./Shell";

export const router = createBrowserRouter([
  { path: "/login", element: <LoginPage /> },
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
    ],
  },
  { path: "*", element: <Navigate to="/" replace /> },
]);
