package org.example.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.example.model.SessionUser;
import org.example.model.Role;
import org.example.service.AuthService;
import org.example.util.SceneNavigator;
import org.example.util.Session;
import org.example.util.ThemeManager;

import java.io.IOException;
import java.sql.SQLException;

public class MainController {

    @FXML private Label welcomeLabel;
    @FXML private Label welcomeRole;
    @FXML private Label navigationStatus;
    @FXML private Button homeItem;
    @FXML private Button usersItem;
    @FXML private Button candidateItem;
    @FXML private Button profileItem;
    @FXML private Button themeButton;
    @FXML private StackPane content;
    @FXML private Node home;
    private Node applicationsListPage;
    private Node assignedApplicationsPage;
    private AssignedApplicationsController assignedApplicationsController;
    @FXML private Button competitionsItem;
    @FXML private Button applicationItem;
    @FXML private Button myApplicationsItem;
    @FXML private Button applicationsListItem;
    @FXML private Button rankingItem;
    @FXML private Button tieBreakItem;
    @FXML private Button contractsItem;
    @FXML private Button paymentsItem;
    @FXML private Button auditItem;
    @FXML private Button backupItem;
    @FXML private Button appealsItem;
    @FXML private Button myAppealsItem;

    private final AuthService authService = new AuthService();
    private Button activeItem;

    @FXML
    private void initialize() {
        SessionUser user = Session.getCurrentUser();


        if (user == null) {
            throw new SecurityException("Sesija nije aktivna. Prijavite se ponovo.");
        }

        welcomeLabel.setText("Dobrodošli, " + user.fullName());
        welcomeRole.setText(user.role().displayName());

        ThemeManager.configureToggle(themeButton);

        boolean canApply = user.role() == Role.STUDENT;
        applicationItem.setVisible(canApply);
        applicationItem.setManaged(canApply);



        boolean isAdmin = user.role() == Role.ADMIN;
        usersItem.setVisible(isAdmin);
        usersItem.setManaged(isAdmin);

        boolean canReadCompetitions = isAdmin || user.role() == Role.KOMISIJA;
        competitionsItem.setVisible(canReadCompetitions);
        competitionsItem.setManaged(canReadCompetitions);

        boolean canReview = isAdmin || user.role() == Role.KOMISIJA;
        applicationsListItem.setVisible(canReview);
        applicationsListItem.setManaged(canReview);
        if (user.role() == Role.KOMISIJA) {
            applicationsListItem.setText("Moje dodijeljene prijave");
            applicationsListItem.setWrapText(true);
        }
        rankingItem.setVisible(canReview);
        rankingItem.setManaged(canReview);

        tieBreakItem.setVisible(canReview);
        tieBreakItem.setManaged(canReview);
        contractsItem.setVisible(isAdmin);
        contractsItem.setManaged(isAdmin);
        paymentsItem.setVisible(isAdmin);
        paymentsItem.setManaged(isAdmin);
        auditItem.setVisible(isAdmin);
        auditItem.setManaged(isAdmin);
        backupItem.setVisible(isAdmin);
        backupItem.setManaged(isAdmin);
        appealsItem.setVisible(canReview);
        appealsItem.setManaged(canReview);

        boolean isStudent = user.role() == Role.STUDENT;
        myApplicationsItem.setVisible(isStudent);
        myApplicationsItem.setManaged(isStudent);
        myAppealsItem.setVisible(isStudent);
        myAppealsItem.setManaged(isStudent);
        candidateItem.setVisible(isStudent);
        candidateItem.setManaged(isStudent);

        activeItem = homeItem;
    }

    @FXML
    private void onHome() {
        setPage(homeItem, home);
    }

    @FXML
    private void onApplication() {
        SessionUser user = Session.getCurrentUser();
        if (user != null && user.role() == Role.STUDENT) {
            loadPage(applicationItem, "application.fxml");
        }
    }

    @FXML
    private void onUsers() {
        if (Session.getCurrentUser().role() == Role.ADMIN) {
            loadPage(usersItem, "users.fxml");
        }
    }

    @FXML
    private void onCompetitions() {
        SessionUser user = Session.getCurrentUser();
        if (user == null) return;
        if (user.role() == Role.ADMIN) {
            loadPage(competitionsItem, "competitions.fxml");
        } else if (user.role() == Role.KOMISIJA) {
            loadPage(competitionsItem, "committee-competitions.fxml");
        }
    }

    @FXML
    private void onRanking() {
        SessionUser user = Session.getCurrentUser();
        if (user != null && (user.role() == Role.ADMIN || user.role() == Role.KOMISIJA)) {
            loadPage(rankingItem, "ranking.fxml");
        }
    }


    @FXML
    private void onTieBreakRules() {
        SessionUser user = Session.getCurrentUser();
        if (user != null && (user.role() == Role.ADMIN || user.role() == Role.KOMISIJA)) {
            loadPage(tieBreakItem, "tie-break-rules.fxml");
        }
    }

    @FXML
    private void onContracts() {
        SessionUser user = Session.getCurrentUser();
        if (user != null && user.role() == Role.ADMIN) loadPage(contractsItem, "contracts.fxml");
    }

    @FXML
    private void onPayments() {
        SessionUser user = Session.getCurrentUser();
        if (user != null && user.role() == Role.ADMIN) loadPage(paymentsItem, "payments.fxml");
    }

    @FXML
    private void onAuditLog() {
        SessionUser user = Session.getCurrentUser();
        if (user != null && user.role() == Role.ADMIN) loadPage(auditItem, "audit-log.fxml");
    }

    @FXML
    private void onBackups() {
        SessionUser user = Session.getCurrentUser();
        if (user != null && user.role() == Role.ADMIN) loadPage(backupItem, "backups.fxml");
    }

    @FXML
    private void onAppeals() {
        SessionUser user = Session.getCurrentUser();
        if (user != null && (user.role() == Role.ADMIN || user.role() == Role.KOMISIJA)) {
            loadPage(appealsItem, "appeals.fxml");
        }
    }

    @FXML
    private void onMyApplications() {
        SessionUser user = Session.getCurrentUser();
        if (user != null && user.role() == Role.STUDENT) {
            loadPage(myApplicationsItem, "my-applications.fxml");
        }
    }

    @FXML
    private void onMyAppeals() {
        SessionUser user = Session.getCurrentUser();
        if (user != null && user.role() == Role.STUDENT) {
            loadPage(myAppealsItem, "my-appeals.fxml");
        }
    }

    @FXML
    private void onApplicationsList() {
        SessionUser user = Session.getCurrentUser();

        if (user == null || (user.role() != Role.ADMIN && user.role() != Role.KOMISIJA)) {
            return;
        }

        if (user.role() == Role.KOMISIJA) {
            openAssignedApplications();
            return;
        }

        if (applicationsListPage != null && user.role() == Role.ADMIN) {
            setPage(applicationsListItem, applicationsListPage);
            return;
        }

        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/view/applications-list.fxml")
            );

            Node page = loader.load();

            ApplicationsListController controller =
                    loader.getController();

            controller.setOnOpenDetails(this::openApplicationDetails);

            applicationsListPage = page;
            setPage(applicationsListItem, page);

        } catch (IOException exception) {
            AccountTask.message(
                    navigationStatus,
                    "Lista prijava nije dostupna.",
                    true
            );
        }
    }

    private void openAssignedApplications() {
        try {
            if (assignedApplicationsPage == null) {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/assigned-applications.fxml"));
                Node page = loader.load();
                AssignedApplicationsController controller = loader.getController();
                controller.setOnOpenDetails(this::openApplicationDetails);
                assignedApplicationsPage = page;
                assignedApplicationsController = controller;
            }
            // Preserve filters but re-read permissions, assignments and statuses on every return.
            assignedApplicationsController.refresh();
            setPage(applicationsListItem, assignedApplicationsPage);
        } catch (IOException exception) {
            AccountTask.message(navigationStatus, "Moje dodijeljene prijave nisu dostupne.", true);
        }
    }

    private void openApplicationDetails(long applicationId) {

        SessionUser user = Session.getCurrentUser();

        if (user == null || (user.role() != Role.ADMIN && user.role() != Role.KOMISIJA)) {
            return;
        }

        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/view/application-details.fxml")
            );

            Node page = loader.load();

            ApplicationDetailsController controller =
                    loader.getController();

            controller.setOnBack(this::onApplicationsList);
            controller.setApplicationId(applicationId);

            setPage(applicationsListItem, page);

        } catch (IOException exception) {
            AccountTask.message(
                    navigationStatus,
                    "Detalji prijave nisu dostupni.",
                    true
            );
        }
    }


    @FXML
    private void onCandidate() {
        SessionUser user = Session.getCurrentUser();
        if (user != null && user.role() == Role.STUDENT) {
            loadPage(candidateItem, "candidate.fxml");
        }
    }

    @FXML
    private void onProfile() {
        loadPage(profileItem, "profile.fxml");
    }

    private void loadPage(Button item, String view) {
        if (item == applicationsListItem) {
            onApplicationsList();
            return;
        }
        if (item == activeItem) {
            return;
        }
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/" + view));
            Node page = loader.load();
            if (loader.getController() instanceof ProfileController profile) {
                profile.setOnOpenCandidate(this::onCandidate);
            }
            setPage(item, page);
        } catch (IOException exception) {
            AccountTask.message(navigationStatus, "Ekran nije dostupan.", true);
        }
    }

    private void setPage(Button item, Node page) {
        content.getChildren().setAll(page);
        activeItem.getStyleClass().remove("active");
        activeItem = item;
        activeItem.getStyleClass().add("active");
        AccountTask.message(navigationStatus, "", false);
    }


    @FXML
    private void onLogout() throws IOException {
        SessionUser user = Session.getCurrentUser();

        // Lokalna sesija se uklanja odmah, nezavisno od baze.
        Session.clear();

        if (user != null) {
            Thread thread = new Thread(() -> {
                try {
                    authService.logout(user);
                } catch (SQLException exception) {
                    // Neuspjeh audit zapisa ne vraća odjavljenu sesiju.
                }
            }, "logout-audit");

            thread.setDaemon(true);
            thread.start();
        }

        SceneNavigator.show("login.fxml", "Prijava");
    }



}
