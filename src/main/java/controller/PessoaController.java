package controller;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import model.Cliente;
import model.Farmaceutico;
import model.Funcionario;
import model.enums.CargoFuncionario;
import service.ClienteService;
import service.FuncionarioService;

import java.net.URL;
import java.util.ResourceBundle;

public class PessoaController implements Initializable {

    @FXML private Button btnAbaClientes;
    @FXML private Button btnAbaFuncionarios;
    @FXML private TextField txtBuscaPessoa;
    @FXML private Button btnNovaPessoa;

    @FXML private VBox boxTabelaClientes;
    @FXML private TableView<Cliente> tabelaClientes;
    @FXML private TableColumn<Cliente, String> colCliNome;
    @FXML private TableColumn<Cliente, String> colCliCpf;
    @FXML private TableColumn<Cliente, String> colCliTelefone;
    @FXML private TableColumn<Cliente, String> colCliSituacao;

    @FXML private VBox boxTabelaFuncionarios;
    @FXML private TableView<Funcionario> tabelaFuncionarios;
    @FXML private TableColumn<Funcionario, String> colFuncNome;
    @FXML private TableColumn<Funcionario, String> colFuncMatricula;
    @FXML private TableColumn<Funcionario, String> colFuncCargo;
    @FXML private TableColumn<Funcionario, String> colFuncSituacao;

    @FXML private Label lblContadorPessoas;

    @FXML private Label lblTituloFormPessoa;
    @FXML private Label lblSubtituloPessoa;
    @FXML private TextField txtNomePessoa;
    @FXML private TextField txtCpfPessoa;
    @FXML private TextField txtTelefonePessoa;

    @FXML private VBox boxCamposCliente;
    @FXML private TextField txtEnderecoCliente;
    @FXML private TextField txtPontosFidelidade;

    @FXML private VBox boxCamposFuncionario;
    @FXML private TextField txtMatricula;
    @FXML private ComboBox<CargoFuncionario> cbCargoFuncionario;
    @FXML private VBox boxRegistroCrf;
    @FXML private TextField txtCrf;

    @FXML private CheckBox chkPessoaAtivo;
    @FXML private Button btnExcluirPessoa;
    @FXML private Button btnCancelarPessoa;
    @FXML private Button btnSalvarPessoa;

    private boolean modoCliente = true;
    private ClienteService clienteService;
    private FuncionarioService funcionarioService;

    private final ObservableList<Cliente> listaClientes = FXCollections.observableArrayList();
    private final ObservableList<Funcionario> listaFuncionarios = FXCollections.observableArrayList();
    private FilteredList<Cliente> filtroClientes;
    private FilteredList<Funcionario> filtroFuncionarios;

    private Cliente clienteSelecionado;
    private Funcionario funcionarioSelecionado;

    private ClienteService getClienteService() {
        if (clienteService == null) clienteService = new ClienteService();
        return clienteService;
    }

    private FuncionarioService getFuncionarioService() {
        if (funcionarioService == null) funcionarioService = new FuncionarioService();
        return funcionarioService;
    }

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        cbCargoFuncionario.setItems(FXCollections.observableArrayList(CargoFuncionario.values()));
        cbCargoFuncionario.valueProperty().addListener((obs, oldCargo, newCargo) -> atualizarVisibilidadeCrf(newCargo));
        atualizarVisibilidadeCrf(null);
        configurarColunas();
        carregarDados();
        configurarFiltros();
        configurarSelecoes();
    }

    private void atualizarVisibilidadeCrf(CargoFuncionario cargo) {
        boolean mostrarCrf = cargo == CargoFuncionario.FARMACEUTICO;
        if (boxRegistroCrf != null) {
            boxRegistroCrf.setVisible(mostrarCrf);
            boxRegistroCrf.setManaged(mostrarCrf);
        }
        if (!mostrarCrf && txtCrf != null) {
            txtCrf.clear();
        }
    }

    private void configurarColunas() {
        colCliNome.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNome()));
        colCliCpf.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCpf()));
        colCliTelefone.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getTelefone()));
        colCliSituacao.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().isAtivo() ? "Ativo" : "Inativo"));

        colFuncNome.setCellValueFactory(f -> new SimpleStringProperty(f.getValue().getNome()));
        colFuncMatricula.setCellValueFactory(f -> new SimpleStringProperty(f.getValue().getMatricula()));
        colFuncCargo.setCellValueFactory(f -> new SimpleStringProperty(
                f.getValue().getCargo() != null ? f.getValue().getCargo().name() : ""));
        colFuncSituacao.setCellValueFactory(f -> new SimpleStringProperty(f.getValue().isAtivo() ? "Ativo" : "Inativo"));
    }

    private void carregarDados() {
        try {
            listaClientes.clear();
            listaClientes.addAll(getClienteService().listarTodos());
            filtroClientes = new FilteredList<>(listaClientes, c -> true);
            tabelaClientes.setItems(filtroClientes);

            listaFuncionarios.clear();
            listaFuncionarios.addAll(getFuncionarioService().listarTodos());
            filtroFuncionarios = new FilteredList<>(listaFuncionarios, f -> true);
            tabelaFuncionarios.setItems(filtroFuncionarios);

            atualizarContador();
        } catch (Throwable ignored) {
            filtroClientes = new FilteredList<>(listaClientes, c -> true);
            tabelaClientes.setItems(filtroClientes);
            filtroFuncionarios = new FilteredList<>(listaFuncionarios, f -> true);
            tabelaFuncionarios.setItems(filtroFuncionarios);
            atualizarContador();
        }
    }

    private void configurarFiltros() {
        txtBuscaPessoa.textProperty().addListener((obs, o, n) -> {
            String b = n != null ? n.toLowerCase().trim() : "";
            if (modoCliente && filtroClientes != null) {
                filtroClientes.setPredicate(c -> b.isEmpty() ||
                        c.getNome().toLowerCase().contains(b) ||
                        (c.getCpf() != null && c.getCpf().contains(b)));
            } else if (!modoCliente && filtroFuncionarios != null) {
                filtroFuncionarios.setPredicate(f -> b.isEmpty() ||
                        f.getNome().toLowerCase().contains(b) ||
                        (f.getMatricula() != null && f.getMatricula().toLowerCase().contains(b)));
            }
            atualizarContador();
        });
    }

    private void atualizarContador() {
        int count = modoCliente ? (filtroClientes != null ? filtroClientes.size() : 0)
                                : (filtroFuncionarios != null ? filtroFuncionarios.size() : 0);
        lblContadorPessoas.setText(count + " cadastros encontrados");
    }

    private void configurarSelecoes() {
        tabelaClientes.getSelectionModel().selectedItemProperty().addListener((obs, o, cli) -> {
            if (cli != null) {
                clienteSelecionado = cli;
                txtNomePessoa.setText(cli.getNome());
                txtCpfPessoa.setText(cli.getCpf());
                txtTelefonePessoa.setText(cli.getTelefone());
                txtEnderecoCliente.setText(cli.getEndereco());
                txtPontosFidelidade.setText(String.valueOf(cli.getFidelidadePontos()));
                chkPessoaAtivo.setSelected(cli.isAtivo());
                btnExcluirPessoa.setVisible(true);
            }
        });

        tabelaFuncionarios.getSelectionModel().selectedItemProperty().addListener((obs, o, func) -> {
            if (func != null) {
                funcionarioSelecionado = func;
                txtNomePessoa.setText(func.getNome());
                txtCpfPessoa.setText(func.getCpf());
                txtTelefonePessoa.setText(func.getTelefone());
                txtMatricula.setText(func.getMatricula());
                cbCargoFuncionario.setValue(func.getCargo());
                if (func instanceof Farmaceutico farm) {
                    txtCrf.setText(farm.getCrf());
                } else {
                    txtCrf.clear();
                }
                chkPessoaAtivo.setSelected(func.isAtivo());
                btnExcluirPessoa.setVisible(true);
            }
        });
    }

    @FXML
    public void trocarParaClientes() {
        modoCliente = true;
        btnAbaClientes.getStyleClass().setAll("btn-tab-active");
        btnAbaFuncionarios.getStyleClass().setAll("btn-tab-inactive");

        boxTabelaClientes.setVisible(true);
        boxTabelaClientes.setManaged(true);
        boxTabelaFuncionarios.setVisible(false);
        boxTabelaFuncionarios.setManaged(false);

        boxCamposCliente.setVisible(true);
        boxCamposCliente.setManaged(true);
        boxCamposFuncionario.setVisible(false);
        boxCamposFuncionario.setManaged(false);

        btnNovaPessoa.setText("+ Novo cliente");
        lblTituloFormPessoa.setText("Dados do cliente");
        txtBuscaPessoa.setPromptText("🔍  Buscar cliente por nome ou CPF");
        prepararNovoCadastro();
    }

    @FXML
    public void trocarParaFuncionarios() {
        modoCliente = false;
        btnAbaFuncionarios.getStyleClass().setAll("btn-tab-active");
        btnAbaClientes.getStyleClass().setAll("btn-tab-inactive");

        boxTabelaFuncionarios.setVisible(true);
        boxTabelaFuncionarios.setManaged(true);
        boxTabelaClientes.setVisible(false);
        boxTabelaClientes.setManaged(false);

        boxCamposFuncionario.setVisible(true);
        boxCamposFuncionario.setManaged(true);
        boxCamposCliente.setVisible(false);
        boxCamposCliente.setManaged(false);

        btnNovaPessoa.setText("+ Novo funcionário");
        lblTituloFormPessoa.setText("Dados do funcionário");
        txtBuscaPessoa.setPromptText("🔍  Buscar funcionário por nome ou matrícula");
        prepararNovoCadastro();
    }

    @FXML
    public void prepararNovoCadastro() {
        clienteSelecionado = null;
        funcionarioSelecionado = null;
        tabelaClientes.getSelectionModel().clearSelection();
        tabelaFuncionarios.getSelectionModel().clearSelection();

        txtNomePessoa.clear();
        txtCpfPessoa.clear();
        txtTelefonePessoa.clear();
        txtEnderecoCliente.clear();
        txtPontosFidelidade.clear();
        txtMatricula.clear();
        cbCargoFuncionario.getSelectionModel().clearSelection();
        txtCrf.clear();
        chkPessoaAtivo.setSelected(true);
        if (btnExcluirPessoa != null) {
            btnExcluirPessoa.setVisible(false);
        }
    }

    @FXML
    public void excluirPessoa() {
        try {
            Alert confirmacao = new Alert(Alert.AlertType.CONFIRMATION, "Deseja realmente desativar este registro?", ButtonType.YES, ButtonType.NO);
            confirmacao.setHeaderText("Confirmação de exclusão lógica");
            confirmacao.showAndWait();

            if (confirmacao.getResult() == ButtonType.YES) {
                if (modoCliente && clienteSelecionado != null) {
                    getClienteService().desativar(clienteSelecionado.getId());
                } else if (!modoCliente && funcionarioSelecionado != null) {
                    getFuncionarioService().desativar(funcionarioSelecionado.getId());
                }
                carregarDados();
                prepararNovoCadastro();
            }
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, "Erro ao desativar: " + ex.getMessage()).showAndWait();
        }
    }

    @FXML
    public void salvarPessoa() {
        try {
            String nome = txtNomePessoa.getText();
            String cpf = txtCpfPessoa.getText();
            String tel = txtTelefonePessoa.getText();
            boolean ativo = chkPessoaAtivo.isSelected();

            if (modoCliente) {
                Cliente c = new Cliente(nome, cpf);
                if (clienteSelecionado != null) {
                    c.setId(clienteSelecionado.getId());
                }
                c.setTelefone(tel);
                c.setEndereco(txtEnderecoCliente.getText());
                String pontosTexto = txtPontosFidelidade.getText() != null ? txtPontosFidelidade.getText().trim() : "";
                int pontos;
                try {
                    pontos = pontosTexto.isEmpty() ? 0 : Integer.parseInt(pontosTexto);
                } catch (NumberFormatException nfe) {
                    throw new IllegalArgumentException("Os pontos de fidelidade devem ser um número inteiro válido.");
                }
                c.setFidelidadePontos(pontos);
                c.setAtivo(ativo);

                if (c.getId() == null) getClienteService().cadastrar(c);
                else getClienteService().atualizar(c);
            } else {
                CargoFuncionario cargo = cbCargoFuncionario.getValue();
                Funcionario f;
                if (cargo == CargoFuncionario.FARMACEUTICO) {
                    f = new Farmaceutico(nome, cpf, txtCrf.getText());
                } else {
                    f = new Funcionario(nome, cpf);
                }
                if (funcionarioSelecionado != null) {
                    f.setId(funcionarioSelecionado.getId());
                }
                f.setTelefone(tel);
                f.setMatricula(txtMatricula.getText());
                f.setCargo(cargo);
                f.setAtivo(ativo);

                if (f.getId() == null) getFuncionarioService().cadastrar(f);
                else getFuncionarioService().atualizar(f);
            }
            carregarDados();
            prepararNovoCadastro();
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
        }
    }

    @FXML
    public void cancelarEdicao() {
        prepararNovoCadastro();
    }
}
