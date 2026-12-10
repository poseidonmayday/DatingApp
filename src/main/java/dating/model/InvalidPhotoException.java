package dating.model;

public class InvalidPhotoException extends IllegalArgumentException{
    public InvalidPhotoException(String s) {
        super(s);
    }
}
