package com.quizeria.question;

import jakarta.persistence.*;

@Entity
@Table(name = "bank_question_options")
public class BankQuestionOption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private BankQuestion question;

    @Column(name = "option_text", nullable = false, length = 1000)
    private String optionText;

    @Column(name = "is_correct", nullable = false)
    private boolean correct = false;

    @Column(name = "option_order", nullable = false)
    private int optionOrder;

    public BankQuestionOption() {}

    public BankQuestionOption(String optionText, boolean correct, int optionOrder) {
        this.optionText = optionText;
        this.correct = correct;
        this.optionOrder = optionOrder;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public BankQuestion getQuestion() { return question; }
    public void setQuestion(BankQuestion question) { this.question = question; }

    public String getOptionText() { return optionText; }
    public void setOptionText(String optionText) { this.optionText = optionText; }

    public boolean isCorrect() { return correct; }
    public void setCorrect(boolean correct) { this.correct = correct; }

    public int getOptionOrder() { return optionOrder; }
    public void setOptionOrder(int optionOrder) { this.optionOrder = optionOrder; }
}
