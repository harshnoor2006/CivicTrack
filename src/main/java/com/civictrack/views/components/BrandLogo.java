package com.civictrack.views.components;

import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Span;

/** Custom SVG emblem and CivicTrack brand wordmark used in the navigation drawer and auth hero panel. */
public final class BrandLogo {

    private static final String EMBLEM_SVG = """
            <svg viewBox="0 0 36 36" width="32" height="32" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
              <defs>
                <linearGradient id="ctGrad" x1="0" y1="0" x2="36" y2="36" gradientUnits="userSpaceOnUse">
                  <stop offset="0%" stop-color="#2563eb"/>
                  <stop offset="100%" stop-color="#0ea5e9"/>
                </linearGradient>
              </defs>
              <rect width="36" height="36" rx="10" fill="url(#ctGrad)"/>
              <path d="M18 7.5L26 11v6.2c0 5-3.4 9.4-8 11.3-4.6-1.9-8-6.3-8-11.3V11l8-3.5z" fill="rgba(255,255,255,0.16)" stroke="#ffffff" stroke-width="1.8" stroke-linejoin="round"/>
              <path d="M14.2 17.8l2.6 2.6 5.2-5.4" stroke="#ffffff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>
            </svg>
            """;

    private BrandLogo() {
    }

    /** Creates the brand lockup with an H1 heading ("CivicTrack") and optional subtitle. */
    public static Div createLockup(String subtitle, boolean invertedOnHero) {
        Html icon = new Html(EMBLEM_SVG);
        H1 title = new H1("CivicTrack");
        title.addClassName(invertedOnHero ? "brand-title-hero" : "brand-title");

        Div textCol = new Div(title);
        textCol.addClassName("brand-text-col");
        if (subtitle != null && !subtitle.isBlank()) {
            Span sub = new Span(subtitle);
            sub.addClassName(invertedOnHero ? "brand-subtitle-hero" : "brand-subtitle");
            textCol.add(sub);
        }

        Div wrapper = new Div(icon, textCol);
        wrapper.addClassName("brand-lockup");
        return wrapper;
    }
}
