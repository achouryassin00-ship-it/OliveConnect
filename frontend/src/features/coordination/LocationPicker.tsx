import { useEffect, useRef, useState } from "react";
import L from "leaflet";
import "leaflet/dist/leaflet.css";

const zone = L.latLngBounds([34.3, 9.8], [35.4, 11.2]);

export default function LocationPicker() {
  const [latitude, setLatitude] = useState("");
  const [longitude, setLongitude] = useState("");
  const [message, setMessage] = useState("");
  const container = useRef<HTMLDivElement>(null);
  const mapRef = useRef<L.Map | null>(null);

  useEffect(() => {
    if (!container.current) return;
    const map = L.map(container.current).fitBounds(zone);
    mapRef.current = map;
    L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
      maxZoom: 19,
      attribution:
        '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    })
      .on("tileerror", () =>
        setMessage(
          "Fond de carte indisponible. Vous pouvez saisir les coordonnées.",
        ),
      )
      .addTo(map);
    L.rectangle(zone, { fill: false, interactive: false, weight: 1 }).addTo(
      map,
    );
    map.on("click", ({ latlng }: L.LeafletMouseEvent) => {
      if (!zone.contains(latlng)) {
        setMessage("Choisissez un point dans la zone encadrée de Sfax.");
        return;
      }
      setMessage("");
      setLatitude(latlng.lat.toFixed(6));
      setLongitude(latlng.lng.toFixed(6));
    });
    return () => {
      map.remove();
      mapRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !latitude || !longitude) return;
    const point = L.latLng(Number(latitude), Number(longitude));
    if (!zone.contains(point)) return;
    const marker = L.circleMarker(point, { radius: 7, fillOpacity: 1 }).addTo(
      map,
    );
    if (!map.getBounds().contains(point)) map.panTo(point);
    return () => {
      marker.remove();
    };
  }, [latitude, longitude]);

  return (
    <>
      <p>
        Cliquez sur la carte pour placer le verger ou saisissez ses coordonnées.
      </p>
      <div
        ref={container}
        role="region"
        aria-label="Position du nouveau verger"
        style={{ height: 320, isolation: "isolate" }}
      />
      {message && <p role="status">{message}</p>}
      <label>
        Latitude
        <input
          name="latitude"
          type="number"
          step="any"
          min="34.3"
          max="35.4"
          required
          value={latitude}
          onChange={(e) => setLatitude(e.target.value)}
        />
      </label>
      <label>
        Longitude
        <input
          name="longitude"
          type="number"
          step="any"
          min="9.8"
          max="11.2"
          required
          value={longitude}
          onChange={(e) => setLongitude(e.target.value)}
        />
      </label>
    </>
  );
}
