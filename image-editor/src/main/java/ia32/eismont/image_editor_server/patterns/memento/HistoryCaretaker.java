package ia32.eismont.image_editor_server.patterns.memento;

import org.springframework.stereotype.Component;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

@Component
public class HistoryCaretaker {

    // Внутрішній клас для зберігання історії конкретного користувача
    private static class SessionHistory {
        Deque<ProjectMemento> undoStack = new ArrayDeque<>();
        Deque<ProjectMemento> redoStack = new ArrayDeque<>();
    }

    private final Map<String, SessionHistory> sessions = new HashMap<>();

    private SessionHistory getSession(String sessionId) {
        return sessions.computeIfAbsent(sessionId, k -> new SessionHistory());
    }

    // 1. Збереження стану (перед новою дією)
    public void saveState(String sessionId, ProjectMemento memento) {
        SessionHistory history = getSession(sessionId);
        // Додаємо в Undo
        history.undoStack.push(memento);
        // Очищаємо Redo, бо ми пішли новим шляхом історії
        history.redoStack.clear();
    }

    // 2. Методи для UNDO
    public void pushToRedo(String sessionId, ProjectMemento memento) {
        getSession(sessionId).redoStack.push(memento);
    }

    public ProjectMemento popFromUndo(String sessionId) {
        Deque<ProjectMemento> stack = getSession(sessionId).undoStack;
        return stack.isEmpty() ? null : stack.pop();
    }

    // 3. Методи для REDO
    public void pushToUndo(String sessionId, ProjectMemento memento) {
        getSession(sessionId).undoStack.push(memento);
    }

    public ProjectMemento popFromRedo(String sessionId) {
        Deque<ProjectMemento> stack = getSession(sessionId).redoStack;
        return stack.isEmpty() ? null : stack.pop();
    }

    public void clearHistory(String sessionId) {
        if (sessions.containsKey(sessionId)) {
            SessionHistory h = sessions.get(sessionId);
            h.undoStack.clear();
            h.redoStack.clear();
        }
    }
}