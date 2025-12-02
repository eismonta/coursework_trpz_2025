package ia32.eismont.image_editor_server.service;

import ia32.eismont.image_editor_server.dto.EditorResponse;
import ia32.eismont.image_editor_server.entity.GraphicComponent;
import ia32.eismont.image_editor_server.entity.Layer;
import ia32.eismont.image_editor_server.entity.LayerGroup;
import ia32.eismont.image_editor_server.entity.Project;
import ia32.eismont.image_editor_server.patterns.memento.HistoryCaretaker;
import ia32.eismont.image_editor_server.patterns.memento.ProjectMemento;
import ia32.eismont.image_editor_server.patterns.prototype.ImageState;
import ia32.eismont.image_editor_server.repository.ProjectRepository;
import ia32.eismont.image_editor_server.service.subsystem.FilterEngine;
import ia32.eismont.image_editor_server.service.subsystem.ImageExporter;
import ia32.eismont.image_editor_server.service.subsystem.ImageUtils;
import ia32.eismont.image_editor_server.service.subsystem.TransformationEngine;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Optional;
import java.util.function.UnaryOperator;

@Service
public class EditorService {

    private final ProjectRepository projectRepository;
    private final HistoryCaretaker historyCaretaker;
    private final ImageUtils imageUtils;
    private final FilterEngine filterEngine;
    private final TransformationEngine transformationEngine;
    private final ImageExporter imageExporter;

    @Autowired
    public EditorService(ProjectRepository projectRepository, HistoryCaretaker historyCaretaker, ImageUtils imageUtils, FilterEngine filterEngine, TransformationEngine transformationEngine, ImageExporter imageExporter) {
        this.projectRepository = projectRepository;
        this.historyCaretaker = historyCaretaker;
        this.imageUtils = imageUtils;
        this.filterEngine = filterEngine;
        this.transformationEngine = transformationEngine;
        this.imageExporter = imageExporter;
    }

    @Transactional
    public String uploadImage(String sessionId, MultipartFile file) throws IOException {
        historyCaretaker.clearHistory(sessionId);
        Optional<Project> oldProject = projectRepository.findBySessionId(sessionId);
        oldProject.ifPresent(projectRepository::delete);

        Project project = new Project(sessionId);
        BufferedImage bgImage = imageUtils.readImage(file);
        
        project.addComponent(new Layer(bgImage)); 
        BufferedImage transparent = new BufferedImage(bgImage.getWidth(), bgImage.getHeight(), BufferedImage.TYPE_INT_ARGB);
        project.addComponent(new Layer(transparent)); 

        projectRepository.save(project);
        return imageUtils.encodeToBase64(mergeProjectLayers(project));
    }

    @Transactional
    public void updateDrawingLayer(String sessionId, String base64Image) throws IOException {
        Project project = getProjectOrThrow(sessionId);
        checkEditable(project);
        saveStateToHistory(sessionId, project);

        BufferedImage newDrawing = imageUtils.decodeBase64(base64Image);
        
        // Перевірка на співпадіння розмірів (безпека)
        BufferedImage bg = project.getComponent(0).getImage();
        if (newDrawing.getWidth() != bg.getWidth() || newDrawing.getHeight() != bg.getHeight()) {
             newDrawing = transformationEngine.resize(newDrawing, bg.getWidth(), bg.getHeight());
        }

        project.getComponent(1).setImage(newDrawing);
        projectRepository.save(project);
    }

    @Transactional
    public String applyFilter(String sessionId, String filterType) {
        Project project = getProjectOrThrow(sessionId);
        checkEditable(project);
        saveStateToHistory(sessionId, project);

        BufferedImage bg = project.getComponent(0).getImage();
        filterEngine.applyFilter(bg, filterType);
        project.getComponent(0).setImage(bg);
        
        projectRepository.save(project);
        return imageUtils.encodeToBase64(bg);
    }

    // --- ТРАНСФОРМАЦІЇ ---
    @Transactional
    public EditorResponse rotateImage(String sessionId, double angle) {
        return applyTransformation(sessionId, img -> transformationEngine.rotate(img, angle));
    }

    @Transactional
    public EditorResponse resizeImage(String sessionId, int width, int height) {
        return applyTransformation(sessionId, img -> transformationEngine.resize(img, width, height));
    }

    @Transactional
    public EditorResponse cropImage(String sessionId, int x, int y, int w, int h) {
        return applyTransformation(sessionId, img -> transformationEngine.crop(img, x, y, w, h));
    }

    private EditorResponse applyTransformation(String sessionId, UnaryOperator<BufferedImage> transform) {
        Project project = getProjectOrThrow(sessionId);
        checkEditable(project);
        saveStateToHistory(sessionId, project);

        // 1. Трансформуємо ФОН
        GraphicComponent bgLayer = project.getComponent(0);
        BufferedImage newBg = transform.apply(bgLayer.getImage());
        bgLayer.setImage(newBg);

        // 2. Трансформуємо МАЛЮНОК (так само!)
        GraphicComponent drawLayer = project.getComponent(1);
        BufferedImage newDraw = transform.apply(drawLayer.getImage());
        drawLayer.setImage(newDraw);

        projectRepository.save(project);
        
        // 3. Повертаємо обидва шари окремо
        return new EditorResponse("Transformed", 
                imageUtils.encodeToBase64(newBg), 
                imageUtils.encodeToBase64(newDraw));
    }

    // --- ІСТОРІЯ ---
    @Transactional
    public EditorResponse undoLastAction(String sessionId) {
        Project project = getProjectOrThrow(sessionId);
        checkEditable(project);
        ProjectMemento memento = historyCaretaker.popFromUndo(sessionId);
        if (memento == null) throw new IllegalStateException("Немає дій для скасування");
        
        historyCaretaker.pushToRedo(sessionId, createMemento(project));
        restoreStateFromMemento(project, memento);
        projectRepository.save(project);
        
        // При Undo повертаємо повні дані
        return new EditorResponse("Undo", 
                imageUtils.encodeToBase64(project.getComponent(0).getImage()), 
                imageUtils.encodeToBase64(project.getComponent(1).getImage()));
    }

    @Transactional
    public EditorResponse redoLastAction(String sessionId) {
        Project project = getProjectOrThrow(sessionId);
        checkEditable(project);
        ProjectMemento memento = historyCaretaker.popFromRedo(sessionId);
        if (memento == null) throw new IllegalStateException("Немає дій для повторення");

        historyCaretaker.pushToUndo(sessionId, createMemento(project));
        restoreStateFromMemento(project, memento);
        projectRepository.save(project);

        return new EditorResponse("Redo", 
                imageUtils.encodeToBase64(project.getComponent(0).getImage()), 
                imageUtils.encodeToBase64(project.getComponent(1).getImage()));
    }

    @Transactional
    public String archiveProject(String sessionId) {
        Project project = getProjectOrThrow(sessionId);
        project.setStatus("ARCHIVED");
        projectRepository.save(project);
        return "Проект архівовано.";
    }

    public byte[] exportProject(String sessionId, String format, float quality) throws IOException {
        Project project = getProjectOrThrow(sessionId);
        BufferedImage finalImage = Compositor.merge(project.getComponents());
        return imageExporter.export(finalImage, format, quality);
    }

    // --- Helpers ---
    private ProjectMemento createMemento(Project project) {
        LayerGroup group = new LayerGroup();
        project.getComponents().forEach(group::add);
        return new ProjectMemento(new ImageState(group.getChildren()));
    }
    private void saveStateToHistory(String sessionId, Project project) {
        historyCaretaker.saveState(sessionId, createMemento(project));
    }
    private void restoreStateFromMemento(Project project, ProjectMemento memento) {
        ImageState state = memento.getState();
        project.getComponents().clear();
        state.getComponents().forEach(project::addComponent);
    }
    private Project getProjectOrThrow(String sessionId) {
        return projectRepository.findBySessionId(sessionId).orElseThrow(() -> new RuntimeException("Not found"));
    }
    private void checkEditable(Project project) {
        if ("ARCHIVED".equals(project.getStatus())) throw new IllegalStateException("Archived");
    }
    private BufferedImage mergeProjectLayers(Project project) {
        return Compositor.merge(project.getComponents());
    }
}