import { useEffect, useRef, useState } from "react";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import { useAuth } from "../../auth/context";
import { LoginForm } from "../../components/LoginForm";
import { PageHeading } from "../../components/ui";
import type { VergerDTO } from "../../types/api";
import { allPages } from "./requests";
import { useWorkspace } from "./useWorkspace";

type Located = VergerDTO & { latitude: number; longitude: number };
const load = (token: string, signal: AbortSignal) =>
  allPages<VergerDTO>(token, "/vergers", signal);

export default function OrchardMap() {
  const { session } = useAuth();
  return (
    <section className="field-page">
      <PageHeading
        title="Carte des vergers"
        description="Explorez les vergers de votre espace."
      />
      {session && !session.expired ? (
        <ConnectedMap key={session.token} token={session.token} />
      ) : (
        <LoginForm />
      )}
    </section>
  );
}

function ConnectedMap({ token }: { token: string }) {
  const { data, error, reload } = useWorkspace(token, load);
  if (error)
    return (
      <p role="alert">
        {error} <button onClick={reload}>Réessayer</button>
      </p>
    );
  if (!data) return <p role="status">Chargement des vergers…</p>;
  const located = data.filter(
    (v): v is Located =>
      typeof v.latitude === "number" &&
      Math.abs(v.latitude) <= 90 &&
      typeof v.longitude === "number" &&
      Math.abs(v.longitude) <= 180,
  );
  return (
    <>
      {data.length > located.length && (
        <p>
          {data.length - located.length} verger(s) sans coordonnées valides.
        </p>
      )}
      <MapView orchards={located} />
    </>
  );
}

function MapView({ orchards }: { orchards: Located[] }) {
  const container = useRef<HTMLDivElement>(null);
  const mapRef = useRef<L.Map | null>(null);
  const markers = useRef(new Map<string, L.CircleMarker>());
  const [tileError, setTileError] = useState(false);
  const [selected, setSelected] = useState("");

  useEffect(() => {
    if (!container.current) return;
    const map = L.map(container.current).setView([34.8, 10.7], 10);
    mapRef.current = map;
    const tiles = L.tileLayer(
      "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
      {
        maxZoom: 19,
        attribution:
          '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
      },
    ).addTo(map);
    tiles.on("tileerror", () => setTileError(true));
    tiles.on("tileload", () => setTileError(false));
    const bounds = L.latLngBounds([]);
    const index = markers.current;
    for (const v of orchards) {
      const position = L.latLng(v.latitude, v.longitude);
      const label = document.createElement("div");
      const name = document.createElement("strong");
      name.textContent = v.nom;
      label.append(
        name,
        document.createElement("br"),
        [v.code, v.commune, v.surfaceHa + " ha"].filter(Boolean).join(" · "),
      );
      const marker = L.circleMarker(position, {
        radius: 8,
        color: "#fff",
        weight: 2,
        fillColor: "#386339",
        fillOpacity: 1,
      })
        .addTo(map)
        .bindPopup(label);
      marker.on("popupopen", () => setSelected(v.id));
      index.set(v.id, marker);
      bounds.extend(position);
    }
    if (bounds.isValid())
      map.fitBounds(bounds, { padding: [30, 30], maxZoom: 14 });
    const observer = new ResizeObserver(() => map.invalidateSize());
    observer.observe(container.current);
    return () => {
      observer.disconnect();
      map.remove();
      index.clear();
      mapRef.current = null;
    };
  }, [orchards]);

  return (
    <>
      {orchards.length ? (
        <label>
          Localiser un verger ({orchards.length}){" "}
          <select
            value={selected}
            onChange={(e) => {
              setSelected(e.target.value);
              const marker = markers.current.get(e.target.value);
              if (marker) {
                mapRef.current?.setView(marker.getLatLng(), 15);
                marker.openPopup();
              }
            }}
          >
            <option disabled value="">
              Choisir un verger
            </option>
            {orchards.map((v) => (
              <option key={v.id} value={v.id}>
                {v.nom} · {v.code}
              </option>
            ))}
          </select>
        </label>
      ) : (
        <p>Aucun verger à localiser dans votre espace.</p>
      )}
      {tileError && (
        <p role="status">
          Le fond de carte nécessite une connexion à OpenStreetMap.
        </p>
      )}
      <div
        ref={container}
        role="region"
        aria-label="Carte interactive des vergers"
        style={{
          height: "clamp(330px, 65vh, 760px)",
          width: "100%",
          borderRadius: 12,
          isolation: "isolate",
        }}
      />
    </>
  );
}
