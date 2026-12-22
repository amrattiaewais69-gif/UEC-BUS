import { useEffect, useRef } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';

export interface LiveMarker {
  lat: number;
  lng: number;
  color: 'red' | 'blue' | 'green' | 'gray';
  tooltip: string;
}

export interface TrailSegment {
  points: [number, number][];
  color?: string;
}

interface UseLiveMapOptions {
  center: [number, number];
  zoom: number;
  markers: LiveMarker[];
  trail?: TrailSegment[];
  /** When this changes, the view refits once (e.g. selected bus/trip). */
  followKey?: string;
}

const COLORS: Record<LiveMarker['color'], { color: string; fillColor: string }> = {
  red: { color: '#dc2626', fillColor: '#ef4444' },
  blue: { color: '#0a1f3c', fillColor: '#33578c' },
  green: { color: '#15803d', fillColor: '#22c55e' },
  gray: { color: '#6b7280', fillColor: '#9ca3af' },
};

/** Leaflet map managed imperatively: markers + trail rebuilt when inputs change. */
export function useLiveMap({ center, zoom, markers, trail = [], followKey }: UseLiveMapOptions) {
  const divRef = useRef<HTMLDivElement>(null);
  const mapRef = useRef<L.Map | null>(null);
  const layersRef = useRef<L.LayerGroup | null>(null);
  const fittedRef = useRef(false);

  useEffect(() => {
    if (!divRef.current || mapRef.current) return;
    const map = L.map(divRef.current).setView(center, zoom);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    }).addTo(map);
    layersRef.current = L.layerGroup().addTo(map);
    mapRef.current = map;
    const timer = window.setTimeout(() => map.invalidateSize(), 150);
    return () => {
      window.clearTimeout(timer);
      map.remove();
      mapRef.current = null;
      layersRef.current = null;
      fittedRef.current = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    fittedRef.current = false;
  }, [followKey]);

  useEffect(() => {
    const map = mapRef.current;
    const layers = layersRef.current;
    if (!map || !layers) return;
    layers.clearLayers();
    const bounds: [number, number][] = [];
    markers.forEach((mark) => {
      const style = COLORS[mark.color];
      L.circleMarker([mark.lat, mark.lng], {
        radius: mark.color === 'red' ? 9 : 6,
        color: style.color,
        fillColor: style.fillColor,
        fillOpacity: 0.8,
      })
        .bindTooltip(mark.tooltip)
        .addTo(layers);
      bounds.push([mark.lat, mark.lng]);
    });
    trail.forEach((segment) => {
      if (segment.points.length > 1) {
        L.polyline(segment.points, { color: segment.color ?? '#33578c', weight: 3 }).addTo(layers);
        bounds.push(...segment.points);
      }
    });
    if (bounds.length > 0 && !fittedRef.current) {
      fittedRef.current = true;
      map.fitBounds(L.latLngBounds(bounds).pad(0.2), { animate: true });
    }
  }, [markers, trail]);

  return { divRef, mapRef };
}

export default useLiveMap;
