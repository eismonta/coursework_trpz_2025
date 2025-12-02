package ia32.eismont.image_editor_server.controller;

import ia32.eismont.image_editor_server.dto.EditorResponse;
import ia32.eismont.image_editor_server.service.EditorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Map;

@Controller
public class WebEditorController {

    private final EditorService editorService;

    @Autowired
    public WebEditorController(EditorService editorService) {
        this.editorService = editorService;
    }

    @PostMapping("/api/upload")
    @ResponseBody
    public ResponseEntity<EditorResponse> upload(@RequestParam("file") MultipartFile file, HttpSession session) {
        try {
            String result = editorService.uploadImage(session.getId(), file);
            return ResponseEntity.ok(new EditorResponse("Uploaded", result));
        } catch (IOException e) {
            return ResponseEntity.status(500).body(new EditorResponse("Error", e.getMessage(), true));
        }
    }

    @PostMapping("/api/update")
    @ResponseBody
    public ResponseEntity<EditorResponse> updateLayer(@RequestBody Map<String, String> payload, HttpSession session) {
        try {
            editorService.updateDrawingLayer(session.getId(), payload.get("image"));
            return ResponseEntity.ok(new EditorResponse("Updated", null));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(new EditorResponse("Error", e.getMessage(), true));
        }
    }

    @PostMapping("/api/process/{action}")
    @ResponseBody
    public ResponseEntity<EditorResponse> process(@PathVariable String action, HttpSession session) {
        try {
            String result = editorService.applyFilter(session.getId(), action);
            return ResponseEntity.ok(new EditorResponse("Success", result));
        } catch (Exception e) {
            return ResponseEntity.status(403).body(new EditorResponse("Error", e.getMessage(), true));
        }
    }

    // --- TRANSFORMATIONS ---
    @PostMapping("/api/transform/rotate/{angle}")
    @ResponseBody
    public ResponseEntity<EditorResponse> rotate(@PathVariable double angle, HttpSession session) {
        try {
            return ResponseEntity.ok(editorService.rotateImage(session.getId(), angle));
        } catch (Exception e) {
            return ResponseEntity.status(403).body(new EditorResponse("Error", e.getMessage(), true));
        }
    }

    @PostMapping("/api/transform/resize")
    @ResponseBody
    public ResponseEntity<EditorResponse> resize(@RequestBody Map<String, Integer> params, HttpSession session) {
        try {
            return ResponseEntity.ok(editorService.resizeImage(session.getId(), params.get("width"), params.get("height")));
        } catch (Exception e) {
            return ResponseEntity.status(403).body(new EditorResponse("Error", e.getMessage(), true));
        }
    }

    @PostMapping("/api/transform/crop")
    @ResponseBody
    public ResponseEntity<EditorResponse> crop(@RequestBody Map<String, Integer> params, HttpSession session) {
        try {
            return ResponseEntity.ok(editorService.cropImage(session.getId(), params.get("x"), params.get("y"), params.get("width"), params.get("height")));
        } catch (Exception e) {
            return ResponseEntity.status(403).body(new EditorResponse("Error", e.getMessage(), true));
        }
    }

    // --- HISTORY ---
    @PostMapping("/api/undo")
    @ResponseBody
    public ResponseEntity<EditorResponse> undo(HttpSession session) {
        try {
            return ResponseEntity.ok(editorService.undoLastAction(session.getId()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(new EditorResponse("Error", e.getMessage(), true));
        }
    }

    @PostMapping("/api/redo")
    @ResponseBody
    public ResponseEntity<EditorResponse> redo(HttpSession session) {
        try {
            return ResponseEntity.ok(editorService.redoLastAction(session.getId()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(new EditorResponse("Error", e.getMessage(), true));
        }
    }

    // --- EXPORT ---
    @GetMapping("/api/download")
    public ResponseEntity<byte[]> download(
            HttpSession session,
            @RequestParam(defaultValue = "png") String format,
            @RequestParam(defaultValue = "1.0") float quality) {
        try {
            byte[] fileBytes = editorService.exportProject(session.getId(), format, quality);
            return ResponseEntity.ok()
                    .header("Content-Disposition", "attachment; filename=\"image." + format + "\"")
                    .header("Content-Type", "image/" + format)
                    .body(fileBytes);
        } catch (IOException e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/api/archive")
    @ResponseBody
    public ResponseEntity<EditorResponse> archive(HttpSession session) {
        String msg = editorService.archiveProject(session.getId());
        return ResponseEntity.ok(new EditorResponse("Archived", msg, false));
    }
}