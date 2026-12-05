"use client";

import { useEffect, useRef, useState } from "react";
import SiteRenderer from "@/components/site/SiteRenderer";
import type { SiteView } from "@/lib/api";

const DESIGN_WIDTH = 1000; // the width the website is drawn at before it is shrunk to fit

/**
 * A website drawn at desktop width and scaled down to whatever space it is given, so a small card
 * shows the real layout. It is a picture: no clicking, no tabbing into it.
 */
export default function ScaledPreview({ site, imageUrl, ratio = 0.8, label }: {
  site: SiteView;
  imageUrl: (assetId: string) => string | undefined;
  /** Height as a share of width (the top of the page is shown), or "auto" to show the whole page. */
  ratio?: number | "auto";
  label: string;
}) {
  const box = useRef<HTMLDivElement>(null);
  const inner = useRef<HTMLDivElement>(null);
  const [width, setWidth] = useState(250);
  const [contentHeight, setContentHeight] = useState(0);

  useEffect(() => {
    const el = box.current;
    const content = inner.current;
    if (!el || !content) return;
    const update = () => {
      setWidth(el.clientWidth || 250);
      setContentHeight(content.offsetHeight);
    };
    update();
    const observer = new ResizeObserver(update);
    observer.observe(el);
    observer.observe(content);
    return () => observer.disconnect();
  }, []);

  // `inert` keeps every link and button in the miniature out of reach of mouse, touch and keyboard.
  useEffect(() => {
    inner.current?.setAttribute("inert", "");
  }, []);

  const scale = width / DESIGN_WIDTH;
  const height = ratio === "auto" ? Math.max(contentHeight * scale, 120) : width * ratio;

  return (
    <div ref={box} className="scaled" role="img" aria-label={label} style={{ height }}>
      <div ref={inner} className="scaled-inner" style={{ width: DESIGN_WIDTH, transform: `scale(${scale})` }}>
        <SiteRenderer site={site} imageUrl={imageUrl} mode="edit" />
      </div>
    </div>
  );
}
