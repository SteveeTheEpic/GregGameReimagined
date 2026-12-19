package de.stevee.greggame.presentation.terminal.ui;

import com.googlecode.lanterna.TerminalPosition;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.MultiWindowTextGUI;
import com.googlecode.lanterna.gui2.BasicWindow;
import com.googlecode.lanterna.gui2.TextBox;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.input.MouseAction;
import com.googlecode.lanterna.input.MouseActionType;
import com.googlecode.lanterna.screen.TerminalScreen;
import com.googlecode.lanterna.terminal.DefaultTerminalFactory;
import com.googlecode.lanterna.terminal.MouseCaptureMode;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;
import de.stevee.greggame.domain.crafting.CraftMultiplier;
import de.stevee.greggame.presentation.terminal.panel.ContextMenuWindow;
import de.stevee.greggame.presentation.terminal.panel.OnScreenKeyboardWindow;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class InputHandlingTest {
    @Test
    void shiftNavigationJumpsFiveRowsAndClampsAtBothEnds() {
        HoverActionListBox list = new HoverActionListBox();
        for (int index = 0; index < 10; index++) list.addItem("Entry " + index, () -> { });

        list.setSelectedIndex(0);
        list.navigateBy(5);
        assertEquals(5, list.getSelectedIndex());
        list.navigateBy(-5);
        assertEquals(0, list.getSelectedIndex());
        list.navigateBy(-5);
        assertEquals(0, list.getSelectedIndex());
        list.navigateBy(50);
        assertEquals(9, list.getSelectedIndex());
    }

    @Test
    void swingMouseClicksAndWheelReachTheTerminalInputQueue() {
        var received = new java.util.ArrayDeque<KeyStroke>();
        var terminal = new com.googlecode.lanterna.terminal.swing.SwingTerminal() {
            @Override
            public void addInput(KeyStroke input) {
                received.add(input);
            }
        };
        terminal.setSize(terminal.getPreferredSize());
        SwingMouseInput.install(terminal);
        var font = terminal.getFontConfiguration();
        int x = 3 * font.getFontWidth() + 1;
        int y = 2 * font.getFontHeight() + 1;
        var position = new TerminalPosition(3, 2);
        for (int button : new int[]{1, 3}) {
            var click = new java.awt.event.MouseEvent(terminal, java.awt.event.MouseEvent.MOUSE_CLICKED,
                    0, 0, x, y, 1, false, button);
            for (var listener : terminal.getMouseListeners()) {
                if (listener instanceof SwingMouseInput) listener.mouseClicked(click);
            }
            MouseAction action = assertInstanceOf(MouseAction.class, received.poll());
            assertEquals(position, action.getPosition());
            assertEquals(button, action.getButton());
            assertEquals(MouseActionType.CLICK_RELEASE, action.getActionType());
        }
        var wheel = new java.awt.event.MouseWheelEvent(terminal, java.awt.event.MouseEvent.MOUSE_WHEEL,
                0, 0, x, y, 0, false, java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -2);
        for (var listener : terminal.getMouseWheelListeners()) listener.mouseWheelMoved(wheel);
        for (int i = 0; i < 2; i++) {
            MouseAction action = assertInstanceOf(MouseAction.class, received.poll());
            assertEquals(position, action.getPosition());
            assertEquals(MouseActionType.SCROLL_UP, action.getActionType());
        }
        assertNull(received.poll());
    }

    @Test
    void mouseHitTestingSelectsScrolledListRowAndActivatesOnlyTheChosenEntry() throws IOException {
        HoverActionListBox list = new HoverActionListBox();
        AtomicInteger firstAction = new AtomicInteger();
        AtomicInteger secondAction = new AtomicInteger();
        list.addItem("First", firstAction::incrementAndGet);
        list.addItem("Second", secondAction::incrementAndGet);
        var terminal = new DefaultTerminalFactory().setInitialTerminalSize(new TerminalSize(80, 24))
                .createHeadlessTerminal();
        TerminalScreen screen = new TerminalScreen(terminal);
        screen.startScreen();
        MultiWindowTextGUI gui = new MultiWindowTextGUI(screen);
        BasicWindow window = new BasicWindow();
        list.setPreferredSize(new TerminalSize(20, 3));
        window.setComponent(list);
        try {
            gui.addWindow(window);
            gui.updateScreen();
            TerminalPosition row = list.getGlobalPosition().withRelativeRow(1);
            MouseAction click = new MouseAction(MouseActionType.CLICK_RELEASE, 1,
                    row.withRelativeColumn(1));
            assertTrue(list.selectByMouse(click));
            assertEquals(1, list.getSelectedIndex());
            list.activateSelectedByMouse();
            assertEquals(0, firstAction.get());
            assertEquals(1, secondAction.get());

            assertFalse(list.selectByMouse(new MouseAction(MouseActionType.CLICK_RELEASE, 1,
                    row.withRelativeRow(1))));
            assertFalse(list.selectByMouse(new MouseAction(MouseActionType.CLICK_RELEASE, 1,
                    new TerminalPosition(40, 40))));
        } finally {
            gui.removeWindow(window);
            screen.stopScreen();
        }
    }

    @Test
    void modifierPrecedenceIsCtrlThenAltAndNormalKeysClearTheState() {
        ModifierState state = new ModifierState();
        state.observe(new KeyStroke('x', true, true, false));
        assertEquals(200, state.quantityMultiplier());
        assertEquals(800, state.quantityMultiplier(4));

        state.observe(new KeyStroke('x', false, true, false));
        assertEquals(8, state.quantityMultiplier());

        state.observe(new KeyStroke('x', false, false, false));
        assertEquals(1, state.quantityMultiplier());
    }

    @Test
    void physicalModifiersCombineWithCustomMultiplierAndDoNotStick() {
        ModifierState state = new ModifierState();
        state.observe(new KeyStroke('x', true, true, false));
        assertEquals(200, state.quantityMultiplier());
        assertEquals(800, state.quantityMultiplier(4));
        state.resetKeyboardModifiers();
        assertEquals(1, state.quantityMultiplier());
    }

    @Test
    void multiplierInputAcceptsMillionAndBillionSuffixesAndRejectsOutOfRangeValues() {
        assertTrue(CraftMultiplier.acceptsInput("1"));
        assertTrue(CraftMultiplier.acceptsInput(""));
        assertTrue(CraftMultiplier.acceptsInput("1Mm"));
        assertTrue(CraftMultiplier.acceptsInput("1Bb"));
        assertFalse(CraftMultiplier.acceptsInput("9223MmBb"));
        assertTrue(CraftMultiplier.acceptsInput("1M"));
        assertFalse(CraftMultiplier.acceptsInput("-1"));
        assertFalse(CraftMultiplier.acceptsInput("1.5"));
        assertFalse(CraftMultiplier.acceptsInput("abc"));
        assertEquals(1, CraftMultiplier.parse("1"));
        assertEquals(1_024, CraftMultiplier.parse("1024"));
        assertEquals(1_000_000, CraftMultiplier.parse("1Mm"));
        assertEquals(1_000_000_000, CraftMultiplier.parse("1Bb"));
        assertEquals("1", CraftMultiplier.formatCompact(1));
        assertEquals("9.999k", CraftMultiplier.formatCompact(9_999));
        assertEquals("10k", CraftMultiplier.formatCompact(10_000));
        assertEquals("1.234Mm", CraftMultiplier.formatCompact(1_234_567));
        assertEquals("1.234Bb", CraftMultiplier.formatCompact(1_234_567_890L));
        assertEquals("9.223e18", CraftMultiplier.formatCompact(Long.MAX_VALUE));
        assertEquals(3_000_000_000L, CraftMultiplier.parse("3Bb"));
        assertEquals(Long.MAX_VALUE, CraftMultiplier.parse("9223372036854775807"));
        assertEquals(Long.MAX_VALUE, CraftMultiplier.MAXIMUM);
        assertThrows(IllegalArgumentException.class, () -> CraftMultiplier.parse(""));
        assertThrows(IllegalArgumentException.class, () -> CraftMultiplier.parse("0"));
        assertThrows(IllegalArgumentException.class, () -> CraftMultiplier.parse("9223372036855Mm"));
        assertThrows(IllegalArgumentException.class, () -> CraftMultiplier.parse("1M"));
        assertThrows(IllegalArgumentException.class, () -> CraftMultiplier.parse("1bb"));
        assertThrows(IllegalArgumentException.class, () -> CraftMultiplier.parse("9223372036854775808"));
        assertThrows(IllegalArgumentException.class, () -> CraftMultiplier.parse("999999999999999999999"));
        assertThrows(IllegalArgumentException.class, () -> CraftMultiplier.formatCompact(0));
        assertEquals(25, CraftMultiplier.effective(1, true, false));
        assertEquals(8, CraftMultiplier.effective(1, false, true));
        assertEquals(200, CraftMultiplier.effective(1, true, true));
        assertEquals(800, CraftMultiplier.effective(4, true, true));
        assertEquals(1_200, CraftMultiplier.effective(6, true, true));
        assertEquals(3_000_000_000L, CraftMultiplier.effective(120_000_000, true, false));
        assertThrows(IllegalArgumentException.class,
                () -> CraftMultiplier.effective(CraftMultiplier.MAXIMUM, true, true));
    }

    @Test
    void onScreenKeyboardAcceptsMouseTextAndCancelRestoresOriginalValue() throws IOException {
        var terminal = new DefaultTerminalFactory().setInitialTerminalSize(new TerminalSize(80, 24))
                .createHeadlessTerminal();
        TerminalScreen screen = new TerminalScreen(terminal);
        screen.startScreen();
        MultiWindowTextGUI gui = new MultiWindowTextGUI(screen);
        BasicWindow base = new BasicWindow();
        TextBox input = new TextBox(new TerminalSize(20, 1), "old");
        base.setComponent(input);
        try {
            gui.addWindow(base);
            gui.updateScreen();
            OnScreenKeyboardWindow keyboard =
                    new OnScreenKeyboardWindow(input, gui, screen.getTerminalSize());
            gui.addWindow(keyboard);
            gui.moveToTop(keyboard);
            gui.updateScreen();

            var xKey = keyboard.getKey("x");
            assertNotNull(xKey);
            assertTrue(keyboard.handleInput(new MouseAction(MouseActionType.CLICK_RELEASE, 1,
                    xKey.getGlobalPosition())));
            var enter = keyboard.getKey("Enter");
            assertNotNull(enter);
            assertTrue(keyboard.handleInput(new MouseAction(MouseActionType.CLICK_RELEASE, 1,
                    enter.getGlobalPosition())));
            assertEquals("oldx", input.getText());
            assertTrue(keyboard.isClosed());

            input.setText("keep");
            OnScreenKeyboardWindow cancelled =
                    new OnScreenKeyboardWindow(input, gui, screen.getTerminalSize());
            gui.addWindow(cancelled);
            gui.updateScreen();
            var clear = cancelled.getKey("Clear");
            assertNotNull(clear);
            cancelled.handleInput(new MouseAction(MouseActionType.CLICK_RELEASE, 1, clear.getGlobalPosition()));
            cancelled.handleInput(new MouseAction(MouseActionType.CLICK_RELEASE, 1,
                    cancelled.getKey("Cancel").getGlobalPosition()));
            assertEquals("keep", input.getText());
        } finally {
            screen.stopScreen();
        }
    }

    @Test
    void contextPopupStaysOnScreenAndMouseExecutesOneContextAction() throws IOException {
        var terminal = new DefaultTerminalFactory()
                .setInitialTerminalSize(new TerminalSize(80, 24))
                .setMouseCaptureMode(MouseCaptureMode.CLICK_RELEASE)
                .createHeadlessTerminal();
        TerminalScreen screen = new TerminalScreen(terminal);
        screen.startScreen();
        MultiWindowTextGUI gui = new MultiWindowTextGUI(screen);
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<Integer> observedMultiplier = new AtomicReference<>(1);
        ContextMenuWindow popup = new ContextMenuWindow(
                () -> List.of(new ContextMenuWindow.ContextAction("run",
                        multiplier -> "Recipe x%d".formatted(multiplier), true, false,
                        calls::incrementAndGet)),
                new TerminalPosition(79, 23), screen.getTerminalSize(),
                observedMultiplier::get, ignored -> { }, () -> { });
        try {
            gui.addWindow(popup);
            gui.updateScreen();
            assertEquals(1, popup.getRenderedMultiplier());
            assertTrue(popup.getPosition().getColumn() + popup.getSize().getColumns() <= 80);
            assertTrue(popup.getPosition().getRow() + popup.getSize().getRows() <= 24);

            observedMultiplier.set(200);
            popup.refreshActions();
            assertEquals(200, popup.getRenderedMultiplier());
            assertEquals(0, calls.get(), "Changing the modifier must not execute the action");
            TerminalPosition actionPosition = popup.getActionList().getGlobalPosition();
            assertTrue(popup.handleInput(new MouseAction(MouseActionType.CLICK_RELEASE, 3, actionPosition)));
            assertEquals(0, calls.get(), "Non-primary clicks must not activate a menu item");
            assertTrue(popup.handleInput(new MouseAction(MouseActionType.CLICK_RELEASE, 1, actionPosition)));
            assertEquals(1, calls.get());
            assertFalse(gui.getWindows().contains(popup));

            ContextMenuWindow outsideDismissal = new ContextMenuWindow(
                    () -> List.of(ContextMenuWindow.ContextAction.of("run", "Run action", calls::incrementAndGet)),
                    new TerminalPosition(2, 2), screen.getTerminalSize(),
                    observedMultiplier::get, ignored -> { }, () -> { });
            gui.addWindow(outsideDismissal);
            assertTrue(outsideDismissal.handleInput(new MouseAction(MouseActionType.CLICK_RELEASE, 1,
                    new TerminalPosition(79, 23))));
            assertEquals(1, calls.get(), "Outside clicks dismiss without triggering menu actions");
            assertFalse(gui.getWindows().contains(outsideDismissal));
        } finally {
            gui.removeWindow(popup);
            screen.stopScreen();
        }
    }

    @Test
    void keyboardEnterActivatesPopupActionAndEscapeDismissesIt() throws IOException {
        var terminal = new DefaultTerminalFactory()
                .setInitialTerminalSize(new TerminalSize(80, 24))
                .createHeadlessTerminal();
        TerminalScreen screen = new TerminalScreen(terminal);
        screen.startScreen();
        MultiWindowTextGUI gui = new MultiWindowTextGUI(screen);
        AtomicInteger calls = new AtomicInteger();
        ContextMenuWindow popup = new ContextMenuWindow(
                () -> List.of(ContextMenuWindow.ContextAction.of("run", "Run action", calls::incrementAndGet)),
                new TerminalPosition(2, 2), screen.getTerminalSize(), () -> 1, ignored -> { }, () -> { });
        try {
            gui.addWindow(popup);
            assertTrue(popup.handleInput(new KeyStroke(KeyType.Enter)));
            assertEquals(1, calls.get());
            assertFalse(gui.getWindows().contains(popup));

            ContextMenuWindow second = new ContextMenuWindow(
                    () -> List.of(ContextMenuWindow.ContextAction.of("run", "Run action", calls::incrementAndGet)),
                    new TerminalPosition(2, 2), screen.getTerminalSize(), () -> 1, ignored -> { }, () -> { });
            gui.addWindow(second);
            assertTrue(second.handleInput(new KeyStroke(KeyType.Escape)));
            assertEquals(1, calls.get());
            assertFalse(gui.getWindows().contains(second));
        } finally {
            screen.stopScreen();
        }
    }
}
