package com.example.hadooploganalyzer.web;

import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

@ControllerAdvice
public class WebExceptionHandler {
    private final LogAnalysisService logAnalysisService;

    public WebExceptionHandler(LogAnalysisService logAnalysisService) {
        this.logAnalysisService = logAnalysisService;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String handleMaxUpload(MaxUploadSizeExceededException ex, Model model) {
        populateBaseModel(model);
        model.addAttribute("error", "File too large. Maximum allowed upload size is 512MB.");
        return "index";
    }

    @ExceptionHandler(MultipartException.class)
    public String handleMultipartError(MultipartException ex, Model model) {
        populateBaseModel(model);
        model.addAttribute("error", "Upload failed. Please check file size and try again.");
        return "index";
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public String handleMissingParameter(MissingServletRequestParameterException ex, Model model) {
        populateBaseModel(model);
        model.addAttribute("error", "Missing request parameter: " + ex.getParameterName() + ".");
        return "index";
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public String handleMissingPart(MissingServletRequestPartException ex, Model model) {
        populateBaseModel(model);
        model.addAttribute("error", "Missing upload part: " + ex.getRequestPartName() + ".");
        return "index";
    }

    private void populateBaseModel(Model model) {
        model.addAttribute("modes", logAnalysisService.supportedModes());
        model.addAttribute("selectedMode", "url");
    }
}
