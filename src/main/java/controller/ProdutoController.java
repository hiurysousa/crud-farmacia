package controller;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Modality;
import javafx.stage.Stage;
import model.Cosmetico;
import model.Medicamento;
import model.Produto;
import service.ProdutoService;

import java.io.IOException;
import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;

public class ProdutoController implements Initializable {

    @FXML private TextField txtBusca;
    @FXML private ComboBox<String> cbFiltroTipo;
    @FXML private Button btnNovoProduto;
    @FXML private Button btnEditarProduto;
    @FXML private Button btnExcluirProduto;

    @FXML private TableView<Produto> tabelaProdutos;
    @FXML private TableColumn<Produto, String> colCodigo;
    @FXML private TableColumn<Produto, String> colNome;
    @FXML private TableColumn<Produto, String> colTipo;
    @FXML private TableColumn<Produto, String> colPreco;
    @FXML private TableColumn<Produto, String> colSituacao;

    private ProdutoService produtoService;
    private final ObservableList<Produto> listaProdutos = FXCollections.observableArrayList();
    private FilteredList<Produto> listaFiltrada;

    private ProdutoService getProdutoService() {
        if (produtoService == null) {
            produtoService = new ProdutoService();
        }
        return produtoService;
    }

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        cbFiltroTipo.setItems(FXCollections.observableArrayList("Todos os tipos", "Medicamento", "Cosmético"));
        cbFiltroTipo.getSelectionModel().selectFirst();

        configurarColunas();
        carregarDados();
        configurarFiltros();
    }

    private void configurarColunas() {
        colCodigo.setCellValueFactory(cellData -> new SimpleStringProperty(cellData.getValue().getCodigoBarras()));
        colNome.setCellValueFactory(cellData -> new SimpleStringProperty(cellData.getValue().getNome()));
        colTipo.setCellValueFactory(cellData -> {
            Produto p = cellData.getValue();
            if (p instanceof Medicamento) return new SimpleStringProperty("Medicamento");
            if (p instanceof Cosmetico) return new SimpleStringProperty("Cosmético");
            return new SimpleStringProperty("Geral");
        });
        colPreco.setCellValueFactory(cellData -> 
            new SimpleStringProperty(String.format("R$ %.2f", cellData.getValue().getPreco())));
        colSituacao.setCellValueFactory(cellData -> 
            new SimpleStringProperty(cellData.getValue().isAtivo() ? "Ativo" : "Inativo"));
    }

    public void carregarDados() {
        try {
            listaProdutos.clear();
            List<Produto> produtos = getProdutoService().listarTodos();
            listaProdutos.addAll(produtos);
            listaFiltrada = new FilteredList<>(listaProdutos, p -> true);
            tabelaProdutos.setItems(listaFiltrada);
        } catch (Throwable e) {
            // Permite exibir a tela vazia caso a conexão falhe
            listaFiltrada = new FilteredList<>(listaProdutos, p -> true);
            tabelaProdutos.setItems(listaFiltrada);
        }
    }

    private void configurarFiltros() {
        txtBusca.textProperty().addListener((obs, oldVal, newVal) -> aplicarFiltros());
        cbFiltroTipo.valueProperty().addListener((obs, oldVal, newVal) -> aplicarFiltros());
    }

    private void aplicarFiltros() {
        if (listaFiltrada == null) return;
        String busca = txtBusca.getText() != null ? txtBusca.getText().toLowerCase().trim() : "";
        String tipo = cbFiltroTipo.getValue();

        listaFiltrada.setPredicate(produto -> {
            boolean bateNomeOuCodigo = busca.isEmpty() ||
                    produto.getNome().toLowerCase().contains(busca) ||
                    (produto.getCodigoBarras() != null && produto.getCodigoBarras().toLowerCase().contains(busca));

            boolean bateTipo = true;
            if ("Medicamento".equals(tipo)) {
                bateTipo = produto instanceof Medicamento;
            } else if ("Cosmético".equals(tipo)) {
                bateTipo = produto instanceof Cosmetico;
            }

            return bateNomeOuCodigo && bateTipo;
        });
    }

    @FXML
    private void abrirModalNovoProduto() {
        abrirModalProduto(null);
    }

    @FXML
    private void abrirModalEditarProduto() {
        Produto selecionado = tabelaProdutos.getSelectionModel().getSelectedItem();
        if (selecionado == null) {
            new Alert(Alert.AlertType.WARNING, "Selecione um produto na tabela para editar!").showAndWait();
            return;
        }
        abrirModalProduto(selecionado);
    }

    @FXML
    private void excluirProdutoSelecionado() {
        Produto selecionado = tabelaProdutos.getSelectionModel().getSelectedItem();
        if (selecionado == null) {
            new Alert(Alert.AlertType.WARNING, "Selecione um produto na tabela para excluir!").showAndWait();
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "Deseja realmente desativar o produto '" + selecionado.getNome() + "'?", ButtonType.YES, ButtonType.NO);
        confirm.setHeaderText("Exclusão lógica de produto");
        confirm.showAndWait();

        if (confirm.getResult() == ButtonType.YES) {
            try {
                getProdutoService().desativar(selecionado.getId());
                carregarDados();
            } catch (Exception ex) {
                new Alert(Alert.AlertType.ERROR, "Erro ao desativar produto: " + ex.getMessage()).showAndWait();
            }
        }
    }

    private void abrirModalProduto(Produto produto) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/produto_form.fxml"));
            Parent root = loader.load();

            ProdutoFormController formCtrl = loader.getController();
            formCtrl.setProdutoController(this);
            if (produto != null) {
                formCtrl.setProdutoParaEdicao(produto);
            }

            Stage modalStage = new Stage();
            modalStage.initModality(Modality.APPLICATION_MODAL);
            modalStage.setTitle(produto == null ? "Novo Produto" : "Editar Produto");
            modalStage.setScene(new Scene(root));
            modalStage.showAndWait();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
