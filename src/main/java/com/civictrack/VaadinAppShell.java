package com.civictrack;

import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.Push;
import com.vaadin.flow.theme.aura.Aura;

/** Vaadin application shell configuration: global stylesheets, push (WebSocket), and the Aura theme. */
@StyleSheet(Aura.STYLESHEET)
@StyleSheet("styles.css")
@Push
public class VaadinAppShell implements AppShellConfigurator {
}
