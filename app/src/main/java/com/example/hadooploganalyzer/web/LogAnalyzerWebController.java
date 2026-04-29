package com.example.hadooploganalyzer.web;

import java.io.IOException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

@Controller
public class LogAnalyzerWebController {
    private final LogAnalysisService logAnalysisService;

    public LogAnalyzerWebController(LogAnalysisService logAnalysisService) {
        this.logAnalysisService = logAnalysisService;
    }

    @GetMapping("/")
    public String index(Model model) {
        populateBaseModel(model, "url");
        return "index";
    }

    @PostMapping("/analyze")
    public String analyze(@RequestParam(value = "mode", defaultValue = "url") String mode,
                          @RequestParam("file") MultipartFile file,
                          Model model) {
        populateBaseModel(model, mode);
        try {
            LogAnalysisService.AnalysisResult result = logAnalysisService.analyze(file, mode);
            model.addAttribute("result", result);
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
        } catch (IOException ex) {
            model.addAttribute("error", "Could not read the uploaded file.");
        }
        return "index";
    }

    private void populateBaseModel(Model model, String mode) {
        model.addAttribute("modes", logAnalysisService.supportedModes());
        model.addAttribute("selectedMode", mode);
    }
}
