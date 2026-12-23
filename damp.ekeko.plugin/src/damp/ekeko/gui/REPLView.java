package damp.ekeko.gui;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.ISchedulingRule;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jface.action.Action;
import org.eclipse.jface.action.IToolBarManager;
import org.eclipse.jface.resource.JFaceResources;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.SashForm;
import org.eclipse.swt.custom.StyleRange;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.custom.VerifyKeyListener;
import org.eclipse.swt.events.VerifyEvent;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.PartInitException;
import org.eclipse.ui.part.ViewPart;
import org.osgi.framework.Bundle;

import ccw.util.BundleUtils;
import ccw.util.osgi.ClojureOSGi;
import ccw.util.osgi.RunnableWithException;
import clojure.lang.AFn;
import clojure.lang.Var;
import damp.ekeko.EkekoPlugin;
import damp.ekeko.REPLController;

/**
 * A read-eval-print loop for launching Ekeko queries from within Eclipse.
 * 
 * Connects to the Ekeko-hosted nREPL server, which is started when needed.
 * Stands in for the REPL view of the Counterclockwise plugin, which can no
 * longer be installed. As in that view, code is typed in the bottom pane, and
 * logged together with its results in the top pane.
 */
public class REPLView extends ViewPart {

	public static final String ID = "damp.ekeko.gui.REPLView";

	private static final String NAMESPACE = "damp.ekeko.repl";
	private static final String PROMPT = "=> ";
	// What has to be evaluated for the queries of the documentation to work.
	private static final String INIT = "(require 'damp.ekeko) (in-ns 'damp.ekeko)";

	private static final int MAX_LOG_LENGTH = 1000000;

	private StyledText log;
	private StyledText input;
	private Action interruptAction;

	private Color inputBackground;
	private Color valueColor;
	private Color errorColor;

	private final List<String> history = new ArrayList<String>();
	private int historyIndex = 0;

	// Only touched by evaluation jobs, which never run concurrently.
	private volatile Object connection;
	private int connectedPort;

	private final Object evaluationOrder = new Object();
	private volatile boolean evaluating;

	public static REPLView open(IWorkbenchPage page) throws PartInitException {
		return (REPLView) page.showView(ID);
	}

	@Override
	public void createPartControl(Composite parent) {
		parent.setLayout(new FillLayout());
		Display display = parent.getDisplay();
		inputBackground = new Color(display, 239, 239, 239);
		valueColor = new Color(display, 0, 128, 0);
		errorColor = new Color(display, 192, 0, 0);

		SashForm sash = new SashForm(parent, SWT.VERTICAL);
		log = new StyledText(sash, SWT.MULTI | SWT.READ_ONLY | SWT.V_SCROLL | SWT.H_SCROLL | SWT.WRAP);
		input = new StyledText(sash, SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL | SWT.BORDER);
		for (StyledText text : new StyledText[] { log, input }) {
			text.setFont(JFaceResources.getTextFont());
			// Always dark on light, so that the syntax colours stay readable.
			text.setBackground(display.getSystemColor(SWT.COLOR_WHITE));
			text.setForeground(display.getSystemColor(SWT.COLOR_BLACK));
			text.setData("org.eclipse.e4.ui.css.disabled", Boolean.TRUE);
			text.setMargins(4, 4, 4, 4);
		}
		sash.setWeights(new int[] { 65, 35 });

		input.setToolTipText("Enter evaluates a complete expression when the cursor is at its end, "
				+ SWT_MOD1_NAME + "+Enter always evaluates. " + SWT_MOD1_NAME + "+Up and " + SWT_MOD1_NAME
				+ "+Down go through earlier expressions.");
		input.addModifyListener(e -> input.setStyleRanges(ClojureSyntax.highlight(input.getText(), 0)));
		input.addVerifyKeyListener(new VerifyKeyListener() {
			@Override
			public void verifyKey(VerifyEvent event) {
				handleKey(event);
			}
		});

		createActions();
		evaluate(INIT, false);
	}

	private static final String SWT_MOD1_NAME = "cocoa".equals(SWT.getPlatform()) ? "Cmd" : "Ctrl";

	private void createActions() {
		interruptAction = new Action("Interrupt") {
			@Override
			public void run() {
				interrupt();
			}
		};
		interruptAction.setToolTipText("Interrupt the running evaluation");
		interruptAction.setEnabled(false);

		Action loadAction = new Action("Load File...") {
			@Override
			public void run() {
				loadFile();
			}
		};
		loadAction.setToolTipText("Evaluate all expressions in a Clojure file");

		Action clearAction = new Action("Clear") {
			@Override
			public void run() {
				log.setText("");
			}
		};
		clearAction.setToolTipText("Clear the log");

		IToolBarManager toolBar = getViewSite().getActionBars().getToolBarManager();
		toolBar.add(interruptAction);
		toolBar.add(loadAction);
		toolBar.add(clearAction);
	}

	private void handleKey(VerifyEvent event) {
		boolean mod1 = (event.stateMask & SWT.MOD1) != 0;
		boolean enter = event.character == SWT.CR || event.character == SWT.LF || event.keyCode == SWT.KEYPAD_CR;
		if (enter) {
			String code = input.getText();
			boolean atEnd = code.substring(input.getCaretOffset()).trim().isEmpty();
			boolean plain = (event.stateMask & SWT.MODIFIER_MASK) == 0;
			if (mod1 || (plain && atEnd && ClojureSyntax.isComplete(code))) {
				event.doit = false;
				submit();
			}
		} else if (mod1 && event.keyCode == SWT.ARROW_UP) {
			event.doit = false;
			showHistory(historyIndex - 1);
		} else if (mod1 && event.keyCode == SWT.ARROW_DOWN) {
			event.doit = false;
			showHistory(historyIndex + 1);
		}
	}

	private void showHistory(int index) {
		if (index < 0 || index > history.size())
			return;
		historyIndex = index;
		input.setText(index == history.size() ? "" : history.get(index));
		input.setCaretOffset(input.getCharCount());
	}

	private void submit() {
		String code = input.getText().trim();
		if (code.isEmpty())
			return;
		if (history.isEmpty() || !history.get(history.size() - 1).equals(code))
			history.add(code);
		historyIndex = history.size();
		input.setText("");
		evaluate(code, true);
	}

	private void loadFile() {
		FileDialog dialog = new FileDialog(getSite().getShell(), SWT.OPEN);
		dialog.setFilterExtensions(new String[] { "*.clj;*.cljc", "*.*" });
		String path = dialog.open();
		if (path != null)
			evaluate("(load-file \"" + path.replace("\\", "\\\\").replace("\"", "\\\"") + "\")", true);
	}

	/** Evaluates code in the background, after the evaluations that were requested before. */
	private void evaluate(final String code, boolean echo) {
		if (echo)
			appendCode(code);
		Job job = new Job("Evaluating in the Ekeko REPL") {
			@Override
			protected IStatus run(IProgressMonitor monitor) {
				try {
					setEvaluating(true);
					call("evaluate", connect(), code, new Listener(echo));
				} catch (Throwable t) {
					disconnect();
					EkekoPlugin.logError("Evaluation in the Ekeko REPL failed", t);
					append(rootMessage(t) + "\n", errorColor);
				} finally {
					setEvaluating(false);
				}
				return Status.OK_STATUS;
			}

			@Override
			protected void canceling() {
				interrupt();
			}
		};
		job.setRule(new EvaluationRule(evaluationOrder));
		job.schedule();
	}

	private static String rootMessage(Throwable t) {
		while (t.getCause() != null)
			t = t.getCause();
		return t.toString();
	}

	private class Listener extends AFn {
		private final boolean showValues;

		Listener(boolean showValues) {
			this.showValues = showValues;
		}

		@Override
		public Object invoke(Object kind, Object text) {
			String string = (String) text;
			switch ((String) kind) {
			case "value":
				if (showValues)
					append(string + "\n", valueColor);
				break;
			case "err":
				append(string, errorColor);
				break;
			case "status":
				append("Evaluation " + string + "\n", errorColor);
				break;
			case "ns":
				setNamespace(string);
				break;
			default:
				append(string, null);
			}
			return null;
		}
	}

	private Object connect() throws Exception {
		int port = REPLController.getCurrent().getServerPort();
		if (connection == null || port != connectedPort) {
			boolean first = connection == null;
			disconnect();
			connection = call("connect", port);
			connectedPort = port;
			if (!first)
				call("evaluate", connection, INIT, new Listener(false));
		}
		return connection;
	}

	private void disconnect() {
		Object old = connection;
		connection = null;
		if (old != null) {
			try {
				call("disconnect", old);
			} catch (Exception e) {
				// The server is gone already.
			}
		}
	}

	private void interrupt() {
		final Object current = connection;
		if (!evaluating || current == null)
			return;
		Job job = new Job("Interrupting the Ekeko REPL") {
			@Override
			protected IStatus run(IProgressMonitor monitor) {
				try {
					call("interrupt", current);
				} catch (Exception e) {
					append(rootMessage(e) + "\n", errorColor);
				}
				return Status.OK_STATUS;
			}
		};
		job.setSystem(true);
		job.schedule();
	}

	private static Object call(final String function, final Object... arguments) throws Exception {
		final Bundle bundle = EkekoPlugin.getDefault().getBundle();
		return ClojureOSGi.withBundle(bundle, new RunnableWithException() {
			@Override
			public Object run() throws Exception {
				Var var = BundleUtils.requireAndGetVar(bundle, NAMESPACE + "/" + function);
				return var.applyTo(clojure.lang.RT.seq(arguments));
			}
		});
	}

	private void inUI(Runnable runnable) {
		Display display = Display.getDefault();
		if (display.isDisposed())
			return;
		display.asyncExec(() -> {
			if (!log.isDisposed())
				runnable.run();
		});
	}

	private void setEvaluating(boolean value) {
		evaluating = value;
		inUI(() -> interruptAction.setEnabled(value));
	}

	private void setNamespace(String namespace) {
		String name = "REPL @ 127.0.0.1:" + connectedPort + " (" + namespace + ")";
		inUI(() -> setPartName(name));
	}

	private void appendCode(String code) {
		startOnNewLine();
		int line = log.getLineCount() - 1;
		int start = log.getCharCount();
		log.append(PROMPT + code + "\n");
		for (StyleRange range : ClojureSyntax.highlight(code, start + PROMPT.length()))
			log.setStyleRange(range);
		log.setLineBackground(line, log.getLineCount() - 1 - line, inputBackground);
		scrollToEnd();
	}

	private void append(String text, Color color) {
		inUI(() -> {
			int start = log.getCharCount();
			log.append(text);
			if (color != null)
				log.setStyleRange(new StyleRange(start, text.length(), color, null));
			int excess = log.getCharCount() - MAX_LOG_LENGTH;
			if (excess > 0)
				log.replaceTextRange(0, log.getOffsetAtLine(log.getLineAtOffset(excess)), "");
			scrollToEnd();
		});
	}

	private void startOnNewLine() {
		int length = log.getCharCount();
		if (length > 0 && !log.getTextRange(length - 1, 1).equals("\n"))
			log.append("\n");
	}

	private void scrollToEnd() {
		log.setTopIndex(log.getLineCount() - 1);
	}

	@Override
	public void setFocus() {
		input.setFocus();
	}

	@Override
	public void dispose() {
		interrupt();
		final Object old = connection;
		connection = null;
		if (old != null) {
			Job job = new Job("Closing the Ekeko REPL") {
				@Override
				protected IStatus run(IProgressMonitor monitor) {
					try {
						call("disconnect", old);
					} catch (Exception e) {
						// The server is gone already.
					}
					return Status.OK_STATUS;
				}
			};
			job.setSystem(true);
			// Leaves the interruption above the time to arrive.
			job.schedule(1000);
		}
		super.dispose();
	}

	private static class EvaluationRule implements ISchedulingRule {
		private final Object owner;

		EvaluationRule(Object owner) {
			this.owner = owner;
		}

		@Override
		public boolean contains(ISchedulingRule rule) {
			return rule == this;
		}

		@Override
		public boolean isConflicting(ISchedulingRule rule) {
			return rule instanceof EvaluationRule && ((EvaluationRule) rule).owner == owner;
		}
	}
}
