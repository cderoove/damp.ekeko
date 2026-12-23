package damp.ekeko;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.handlers.HandlerUtil;

import damp.ekeko.gui.REPLView;


public class REPLStartHandler extends AbstractHandler {
	
	public REPLStartHandler() {
	}

	public Object execute(ExecutionEvent event) throws ExecutionException {		
		try {
			REPLController.getCurrent().startREPLServer();
			Shell shell = HandlerUtil.getActiveWorkbenchWindowChecked(event).getShell();
			MessageDialog.openInformation(shell, 
					"Ekeko-hosted nREPL server started", 
					"Successfully started an Ekeko-hosted nREPL server on port " + REPLController.getCurrent().getServerPort() + ".\n" +
					"Launch queries from the Ekeko REPL view that opens next, or connect to the server using any of the nREPL clients listed at https://nrepl.org/.");
			REPLView.open(HandlerUtil.getActiveWorkbenchWindowChecked(event).getActivePage());
		} catch (Exception e) {
			e.printStackTrace();
		}
		return null;

	}

}