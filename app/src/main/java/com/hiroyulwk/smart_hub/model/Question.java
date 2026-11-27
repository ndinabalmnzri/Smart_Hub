package com.hiroyulwk.smart_hub.model;

import java.util.List;

/**
 * Model for one course question. Used directly by Data Binding in
 * activity_quiz.xml and item_result.xml.
 */
public class Question {

    private final String category;      // e.g. "Ch.5 · Activities & Life Cycles"
    private final String text;
    private final String correctAnswer;
    private final List<String> options;
    private final String path;          // page on the course site, e.g. "/ch5/"
    private final String note;          // short study note shown after answering
    private String userAnswer;

    public Question(String category, String text, String correctAnswer,
                    List<String> options, String path) {
        this(category, text, correctAnswer, options, path, "");
    }

    public Question(String category, String text, String correctAnswer,
                    List<String> options, String path, String note) {
        this.note = note;
        this.category = category;
        this.text = text;
        this.correctAnswer = correctAnswer;
        this.options = options;
        this.path = path;
    }

    public String getCategory() {
        return category;
    }

    public String getText() {
        return text;
    }

    public String getCorrectAnswer() {
        return correctAnswer;
    }

    public List<String> getOptions() {
        return options;
    }

    public String getPath() {
        return path;
    }

    public String getNote() {
        return note;
    }

    public String getUserAnswer() {
        return userAnswer;
    }

    public void setUserAnswer(String userAnswer) {
        this.userAnswer = userAnswer;
    }

    /** True when the answer chosen by the student matches the correct answer. */
    public boolean isCorrect() {
        return userAnswer != null && userAnswer.equals(correctAnswer);
    }
}