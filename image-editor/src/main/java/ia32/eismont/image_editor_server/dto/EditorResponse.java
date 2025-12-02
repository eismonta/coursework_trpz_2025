package ia32.eismont.image_editor_server.dto;

public class EditorResponse {
    private String status;
    private String image;        // Фон (Layer 0)
    private String drawingImage; // Малюнок (Layer 1)
    private String errorMessage;

    // Конструктор для успішної операції (повертає обидва шари)
    public EditorResponse(String status, String image, String drawingImage) {
        this.status = status;
        this.image = image;
        this.drawingImage = drawingImage;
    }

    // Спрощений конструктор (тільки фон)
    public EditorResponse(String status, String image) {
        this.status = status;
        this.image = image;
    }

    // Конструктор помилки
    public EditorResponse(String status, String errorMessage, boolean isError) {
        this.status = status;
        this.errorMessage = errorMessage;
    }

    // Getters & Setters
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getImage() { return image; }
    public void setImage(String image) { this.image = image; }
    public String getDrawingImage() { return drawingImage; }
    public void setDrawingImage(String drawingImage) { this.drawingImage = drawingImage; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
}