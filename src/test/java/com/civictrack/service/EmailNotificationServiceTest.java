package com.civictrack.service;

import com.civictrack.domain.AppUser;
import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintCategory;
import com.civictrack.domain.ComplaintStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailNotificationServiceTest {

    @Mock JavaMailSender mailSender;

    private Complaint complaint;

    @BeforeEach
    void setUp() {
        AppUser citizen = new AppUser();
        citizen.setFullName("Demo Citizen");
        citizen.setEmail("citizen@civictrack.local");

        AppUser officer = new AppUser();
        officer.setFullName("Officer Singh");
        officer.setEmail("officer@civictrack.local");

        complaint = new Complaint();
        complaint.setComplaintCode("CT-1234ABCD");
        complaint.setTitle("Broken streetlight");
        complaint.setCategory(ComplaintCategory.STREETLIGHTS);
        complaint.setLocation("Sector 12");
        complaint.setCitizen(citizen);
        complaint.setAssignedOfficer(officer);
    }

    @Test
    void disabledServiceDoesNotSendEmails() {
        EmailNotificationService service = new EmailNotificationService(mailSender, false, "noreply@civictrack.local");
        service.sendStatusChangeEmail(EmailNotificationService.EmailContext.from(
                complaint, ComplaintStatus.RESOLVED, "Fixed"));
        verifyNoInteractions(mailSender);
    }

    @Test
    void assignedSendsEmailsToBothCitizenAndOfficer() {
        EmailNotificationService service = new EmailNotificationService(mailSender, true, "noreply@civictrack.local");
        service.sendStatusChangeEmail(EmailNotificationService.EmailContext.from(
                complaint, ComplaintStatus.ASSIGNED, null));

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(captor.capture());
        List<SimpleMailMessage> sent = captor.getAllValues();
        assertEquals("citizen@civictrack.local", sent.get(0).getTo()[0]);
        assertTrue(sent.get(0).getSubject().contains("CT-1234ABCD"));
        assertEquals("officer@civictrack.local", sent.get(1).getTo()[0]);
        assertTrue(sent.get(1).getText().contains("Sector 12"));
    }

    @Test
    void resolvedAndRejectedSendEmailsToCitizenWithNoteAndSwallowMailErrors() {
        EmailNotificationService service = new EmailNotificationService(mailSender, true, "noreply@civictrack.local");

        service.sendStatusChangeEmail(EmailNotificationService.EmailContext.from(
                complaint, ComplaintStatus.RESOLVED, "Replaced LED bulb"));
        service.sendStatusChangeEmail(EmailNotificationService.EmailContext.from(
                complaint, ComplaintStatus.REJECTED, "Duplicate report"));
        service.sendStatusChangeEmail(EmailNotificationService.EmailContext.from(
                complaint, ComplaintStatus.UNDER_REVIEW, null));

        verify(mailSender, times(2)).send(any(SimpleMailMessage.class));

        doThrow(new MailSendException("SMTP down")).when(mailSender).send(any(SimpleMailMessage.class));
        assertDoesNotThrow(() -> service.sendStatusChangeEmail(
                EmailNotificationService.EmailContext.from(complaint, ComplaintStatus.RESOLVED, "Fixed")));
    }
}
