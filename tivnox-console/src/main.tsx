import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { RouterProvider } from "react-router";
import { Providers } from "./app/providers";
import { router } from "./app/router";
import { DotPattern } from "./components/fx/Background";
import { usePauseWhenHidden } from "./components/fx/motion";
import "./styles/app.css";

function Frame() {
  usePauseWhenHidden();
  document.documentElement.dataset.theme ??= "dark";
  return (
    <>
      <DotPattern />
      <RouterProvider router={router} />
    </>
  );
}

const root = document.getElementById("root");
if (!root) {
  throw new Error("root");
}
createRoot(root).render(
  <StrictMode>
    <Providers>
      <Frame />
    </Providers>
  </StrictMode>,
);
