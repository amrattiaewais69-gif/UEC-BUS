import { useEffect, useRef } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { useTranslation } from 'react-i18next';
import type { RouteStop } from '../types';

interface StopMapPickerProps {
  latitude: string;
  longitude: string;
  stops: RouteStop[];
  onPick: (latitude: number, longitude: number) => void;
}

const CAIRO: [number, number] = [30.0444, 31.2357];

/**
 * Click-to-pick stop location (OpenStreetMap, no API key). Existing stops show
 * as blue dots, the picked point as a red dot. CircleMarkers avoid the classic
 * broken-default-icon problem with bundlers.
 */
export function StopMapPicker({ latitude, longitude, stops, onPick }: StopMapPickerProps) {
  const { t } = useTranslation();
  const divRef = useRef<HTMLDivElement>(null);
  const mapRef = useRef<L.Map | null>(null);
  const layersRef = useRef<L.LayerGroup | null>(null);
  const placedRef = useRef(false);
  const onPickRef = useRef(onPick);
  onPickRef.current = onPick;

  useEffect(() => {
    if (!divRef.current || mapRef.current) return;
    const map = L.map(divRef.current).setView(CAIRO, 11);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    }).addTo(map);
    map.on('click', (event: L.LeafletMouseEvent) => {
      onPickRef.current(
        Math.round(event.latlng.lat * 1e6) / 1e6,
        Math.round(event.latlng.lng * 1e6) / 1e6,
      );
    });
    layersRef.current = L.layerGroup().addTo(map);
    mapRef.current = map;
    // the modal animates open; ensure tiles lay out after paint
    const timer = window.setTimeout(() => map.invalidateSize(), 150);
    return () => {
      window.clearTimeout(timer);
      map.remove();
      mapRef.current = null;
      layersRef.current = null;
      placedRef.current = false;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    const layers = layersRef.current;
    if (!map || !layers) return;
    layers.clearLayers();
    stops.forEach((stop) => {
      if (typeof stop.latitude !== 'number' || typeof stop.longitude !== 'number') return;
      L.circleMarker([stop.latitude, stop.longitude], {
        radius: 6,
        color: '#0a1f3c',
        fillColor: '#33578c',
        fillOpacity: 0.7,
      })
        .bindTooltip(`#${stop.sequence} ${stop.stopName}`)
        .addTo(layers);
    });
    const lat = Number(latitude);
    const lng = Number(longitude);
    if (Number.isFinite(lat) && Number.isFinite(lng)) {
      L.circleMarker([lat, lng], {
        radius: 8,
        color: '#dc2626',
        fillColor: '#ef4444',
        fillOpacity: 0.8,
      }).addTo(layers);
      if (!placedRef.current) {
        placedRef.current = true;
        map.setView([lat, lng], Math.max(map.getZoom(), 14));
      }
    } else {
      placedRef.current = false;
    }
  }, [stops, latitude, longitude]);

  return (
    <div>
      <div ref={divRef} dir="ltr" className="h-64 w-full overflow-hidden rounded-lg border border-gray-200" />
      <p className="mt-1 text-xs text-gray-500">{t('transport.routes.mapHint')}</p>
    </div>
  );
}

export default StopMapPicker;
