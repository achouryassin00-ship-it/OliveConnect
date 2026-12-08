import { lazy, Suspense, useEffect } from "react";
import { Routes, Route, Navigate, Link, useLocation } from "react-router-dom";
import { Layout } from "./components/Layout";
import { Dashboard } from "./pages/Dashboard";
import { ModulePage } from "./pages/Modules";
import { Administration } from "./pages/Administration";
import { AuthPage } from "./pages/Auth";
import { HelpPage } from "./pages/Help";
import { HarvestPage } from "./features/harvests/HarvestPage";
import { FieldPage } from "./features/terrain/FieldPage";
import { Planning } from "./features/coordination/Planning";
import { Orchards } from "./features/coordination/Orchards";
import { PressoirPage } from "./features/pressoir/PressoirPage";
import { AlertsPage } from "./features/alertes/AlertsPage";
import { apiEnabled } from "./api/config";
const OrchardMap = lazy(() => import("./features/coordination/OrchardMap"));
export function App() {
  const { pathname } = useLocation();
  useEffect(() => {
    document.title = `OliveConnect · ${pathname.slice(1) || "dashboard"}`;
    document.getElementById("main")?.focus();
    window.scrollTo(0, 0);
  }, [pathname]);
  return (
    <Routes>
      <Route path="connexion" element={<AuthPage />} />
      <Route path="inscription" element={<AuthPage register />} />
      <Route element={<Layout />}>
        <Route index element={<Navigate to="/dashboard" replace />} />
        <Route path="dashboard" element={<Dashboard />} />
        <Route path="collectes/*" element={<HarvestPage />} />
        <Route path="demo/collectes/*" element={<HarvestPage forceDemo />} />
        <Route
          path="tournees/:id?"
          element={
            apiEnabled ? <FieldPage /> : <ModulePage module="tournees" />
          }
        />
        <Route
          path="pressoir"
          element={
            apiEnabled ? <PressoirPage /> : <ModulePage module="pressoir" />
          }
        />
        <Route
          path="alertes"
          element={
            apiEnabled ? <AlertsPage /> : <ModulePage module="alertes" />
          }
        />
        {apiEnabled && <Route path="planification" element={<Planning />} />}
        <Route
          path="vergers"
          element={apiEnabled ? <Orchards /> : <ModulePage module="vergers" />}
        />
        <Route
          path="carte"
          element={
            apiEnabled ? (
              <Suspense fallback={<p role="status">Chargement de la carte…</p>}>
                <OrchardMap />
              </Suspense>
            ) : (
              <ModulePage module="carte" />
            )
          }
        />
        <Route path="administration" element={apiEnabled ? <Administration /> : <ModulePage module="administration" />} />
        {["ressources", "statistiques"].map((module) => (
          <Route
            key={module}
            path={module}
            element={<ModulePage key={module} module={module} />}
          />
        ))}
        <Route path="aide" element={<HelpPage />} />
        <Route
          path="*"
          element={
            <div className="data-state">
              <h1>Page introuvable</h1>
              <p>Cette adresse ne correspond à aucun espace OliveConnect.</p>
              <Link className="button" to="/dashboard">
                Revenir au tableau de bord
              </Link>
            </div>
          }
        />
      </Route>
    </Routes>
  );
}
