package controller;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

import java.io.IOException;
import java.net.URL;
import java.util.ResourceBundle;

public class PrincipalController implements Initializable {

    @FXML private Button btnNavInicio;
    @FXML private Button btnNavVendas;
    @FXML private Button btnNavProdutos;
    @FXML private Button btnNavEstoque;
    @FXML private Button btnNavPessoas;
    @FXML private Button btnNavReceitas;

    @FXML private Label lblHeaderCategoria;
    @FXML private Label lblHeaderUsuario;
    @FXML private Label lblHeaderCargo;

    @FXML private StackPane conteudoArea;

    private Button botaoAtivo;

    private static PrincipalController instancia;

    public static PrincipalController getInstancia() {
        return instancia;
    }

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        instancia = this;
        botaoAtivo = btnNavInicio;
        navegarParaInicio();
    }

    @FXML
    public void navegarParaInicio() {
        definirAbaAtiva(btnNavInicio, "Visão geral");
        carregarTela("/view/dashboard.fxml");
    }

    @FXML
    public void navegarParaVendas() {
        definirAbaAtiva(btnNavVendas, "Atendimento");
        carregarTela("/view/vendas.fxml");
    }

    @FXML
    public void navegarParaProdutos() {
        definirAbaAtiva(btnNavProdutos, "Cadastro de produtos");
        carregarTela("/view/produtos.fxml");
    }

    @FXML
    public void navegarParaEstoque() {
        definirAbaAtiva(btnNavEstoque, "Controle de estoque");
        carregarTela("/view/estoque.fxml");
    }

    @FXML
    public void navegarParaPessoas() {
        definirAbaAtiva(btnNavPessoas, "Cadastros");
        carregarTela("/view/pessoas.fxml");
    }

    @FXML
    public void navegarParaReceitas() {
        definirAbaAtiva(btnNavReceitas, "Registro de prescrições");
        carregarTela("/view/receitas.fxml");
    }

    private void definirAbaAtiva(Button botao, String categoria) {
        if (botaoAtivo != null) {
            botaoAtivo.getStyleClass().remove("active");
        }
        botaoAtivo = botao;
        if (!botaoAtivo.getStyleClass().contains("active")) {
            botaoAtivo.getStyleClass().add("active");
        }
        if (lblHeaderCategoria != null) {
            lblHeaderCategoria.setText(categoria);
        }
    }

    public void carregarTela(String fxmlPath) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            Node node = loader.load();
            conteudoArea.getChildren().setAll(node);
        } catch (Throwable e) {
            e.printStackTrace();
            Label erroLabel = new Label("Erro ao carregar a tela: " + e.getMessage());
            erroLabel.setStyle("-fx-text-fill: #D32F2F; -fx-font-size: 14px; -fx-padding: 20;");
            conteudoArea.getChildren().setAll(erroLabel);
        }
    }

    public StackPane getConteudoArea() {
        return conteudoArea;
    }
}
