package controller;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import model.Cosmetico;
import model.Medicamento;
import model.Produto;
import model.enums.CategoriaRegulatoria;
import model.enums.CategoriaUsoCosmetico;
import model.enums.TipoMedicamento;
import model.enums.TipoUso;
import service.ProdutoService;

import java.math.BigDecimal;
import java.net.URL;
import java.util.ResourceBundle;

public class ProdutoFormController implements Initializable {

    @FXML private Label lblTituloModal;
    @FXML private Button btnFechar;
    @FXML private Button btnAbaMedicamento;
    @FXML private Button btnAbaCosmetico;

    @FXML private TextField txtNome;
    @FXML private TextField txtCodigoBarras;
    @FXML private TextField txtFabricante;
    @FXML private TextField txtPrecoVenda;
    @FXML private TextField txtDosagem;
    @FXML private VBox boxDosagem;

    @FXML private VBox painelCamposMedicamento;
    @FXML private TextField txtPrincipioAtivo;
    @FXML private ComboBox<TipoMedicamento> cbTipoMedicamento;
    @FXML private ComboBox<CategoriaRegulatoria> cbCategoriaRegulatoria;
    @FXML private ComboBox<TipoUso> cbTipoUso;
    @FXML private TextField txtRegistroAnvisa;

    @FXML private VBox painelCamposCosmetico;
    @FXML private ComboBox<CategoriaUsoCosmetico> cbCategoriaUso;
    @FXML private CheckBox chkHipoalergenico;

    @FXML private CheckBox chkProdutoAtivo;
    @FXML private Button btnCancelar;
    @FXML private Button btnSalvar;

    private boolean isMedicamento = true;
    private Produto produtoEmEdicao;
    private ProdutoController produtoController;
    private ProdutoService produtoService;

    private ProdutoService getProdutoService() {
        if (produtoService == null) {
            produtoService = new ProdutoService();
        }
        return produtoService;
    }

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        cbTipoMedicamento.setItems(FXCollections.observableArrayList(TipoMedicamento.values()));
        cbCategoriaRegulatoria.setItems(FXCollections.observableArrayList(CategoriaRegulatoria.values()));
        cbTipoUso.setItems(FXCollections.observableArrayList(TipoUso.values()));
        cbCategoriaUso.setItems(FXCollections.observableArrayList(CategoriaUsoCosmetico.values()));
    }

    public void setProdutoController(ProdutoController controller) {
        this.produtoController = controller;
    }

    public void setProdutoParaEdicao(Produto produto) {
        this.produtoEmEdicao = produto;
        if (produto != null) {
            lblTituloModal.setText("Editar produto");
            btnSalvar.setText("Salvar alterações");
            txtNome.setText(produto.getNome());
            txtCodigoBarras.setText(produto.getCodigoBarras());
            txtFabricante.setText(produto.getFabricante());
            txtPrecoVenda.setText(produto.getPreco().toPlainString());
            chkProdutoAtivo.setSelected(produto.isAtivo());

            if (produto instanceof Medicamento med) {
                selecionarMedicamento();
                txtDosagem.setText(med.getDosagem());
                txtPrincipioAtivo.setText(med.getPrincipioAtivo());
                cbTipoMedicamento.setValue(med.getTipo());
                cbCategoriaRegulatoria.setValue(med.getCategoriaRegulatoria());
                cbTipoUso.setValue(med.getTipoUso());
                txtRegistroAnvisa.setText(med.getRegistroAnvisa());
            } else if (produto instanceof Cosmetico cos) {
                selecionarCosmetico();
                cbCategoriaUso.setValue(cos.getCategoriaUso());
                chkHipoalergenico.setSelected(cos.isHipoalergenico());
            }

            // Impede troca de tipo (Medicamento <-> Cosmético) durante a edição de um produto já salvo
            btnAbaMedicamento.setDisable(true);
            btnAbaCosmetico.setDisable(true);
        }
    }

    @FXML
    public void selecionarMedicamento() {
        isMedicamento = true;
        btnAbaMedicamento.getStyleClass().remove("btn-tab-inactive");
        if (!btnAbaMedicamento.getStyleClass().contains("btn-tab-active")) {
            btnAbaMedicamento.getStyleClass().add("btn-tab-active");
        }

        btnAbaCosmetico.getStyleClass().remove("btn-tab-active");
        if (!btnAbaCosmetico.getStyleClass().contains("btn-tab-inactive")) {
            btnAbaCosmetico.getStyleClass().add("btn-tab-inactive");
        }

        painelCamposMedicamento.setVisible(true);
        painelCamposMedicamento.setManaged(true);
        boxDosagem.setVisible(true);
        boxDosagem.setManaged(true);

        painelCamposCosmetico.setVisible(false);
        painelCamposCosmetico.setManaged(false);
    }

    @FXML
    public void selecionarCosmetico() {
        isMedicamento = false;
        btnAbaCosmetico.getStyleClass().remove("btn-tab-inactive");
        if (!btnAbaCosmetico.getStyleClass().contains("btn-tab-active")) {
            btnAbaCosmetico.getStyleClass().add("btn-tab-active");
        }

        btnAbaMedicamento.getStyleClass().remove("btn-tab-active");
        if (!btnAbaMedicamento.getStyleClass().contains("btn-tab-inactive")) {
            btnAbaMedicamento.getStyleClass().add("btn-tab-inactive");
        }

        painelCamposMedicamento.setVisible(false);
        painelCamposMedicamento.setManaged(false);
        boxDosagem.setVisible(false);
        boxDosagem.setManaged(false);

        painelCamposCosmetico.setVisible(true);
        painelCamposCosmetico.setManaged(true);
    }

    @FXML
    public void salvarProduto() {
        try {
            String precoTexto = txtPrecoVenda.getText() != null ? txtPrecoVenda.getText().trim().replace(",", ".") : "";
            BigDecimal preco;
            try {
                preco = new BigDecimal(precoTexto);
            } catch (NumberFormatException nfe) {
                throw new IllegalArgumentException("Informe um preço de venda numérico válido (ex: 19,90).");
            }

            String nome = txtNome.getText();
            String codBarras = txtCodigoBarras.getText();
            String fabricante = txtFabricante.getText();

            Produto p;

            if (isMedicamento) {
                Medicamento med = new Medicamento(nome, fabricante, preco, codBarras);
                med.setAtivo(chkProdutoAtivo.isSelected());
                med.setDosagem(txtDosagem.getText());
                med.setPrincipioAtivo(txtPrincipioAtivo.getText());
                med.setTipo(cbTipoMedicamento.getValue());
                med.setCategoriaRegulatoria(cbCategoriaRegulatoria.getValue());
                med.setTipoUso(cbTipoUso.getValue());
                med.setRegistroAnvisa(txtRegistroAnvisa.getText());
                p = med;
            } else {
                Cosmetico cos = new Cosmetico(nome, fabricante, preco, codBarras);
                cos.setAtivo(chkProdutoAtivo.isSelected());
                cos.setCategoriaUso(cbCategoriaUso.getValue());
                cos.setHipoalergenico(chkHipoalergenico.isSelected());
                p = cos;
            }

            if (produtoEmEdicao != null) {
                p.setId(produtoEmEdicao.getId());
            }

            if (p.getId() == null) {
                getProdutoService().cadastrar(p);
            } else {
                getProdutoService().atualizar(p);
            }

            if (produtoController != null) {
                produtoController.carregarDados();
            }
            fecharJanela();
        } catch (Exception ex) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Erro ao salvar");
            alert.setHeaderText("Não foi possível salvar o produto");
            alert.setContentText(ex.getMessage());
            alert.showAndWait();
        }
    }

    @FXML
    public void cancelar() {
        fecharJanela();
    }

    private void fecharJanela() {
        Stage stage = (Stage) btnCancelar.getScene().getWindow();
        if (stage != null) {
            stage.close();
        }
    }
}
