/**
 * 
 */
package com.example.iso.clearing.iso20022;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import org.springframework.stereotype.Service;

import com.example.iso.clearing.api.PaymentRequest;
import com.example.iso.clearing.model.PaymentEntity;
import com.prowidesoftware.swift.model.mx.MxPacs00200110;
import com.prowidesoftware.swift.model.mx.MxPacs00800108;
import com.prowidesoftware.swift.model.mx.MxPain00100109;
import com.prowidesoftware.swift.model.mx.dic.AccountIdentification4Choice;
import com.prowidesoftware.swift.model.mx.dic.ActiveCurrencyAndAmount;
import com.prowidesoftware.swift.model.mx.dic.CashAccount38;
import com.prowidesoftware.swift.model.mx.dic.CreditTransferTransaction32;
import com.prowidesoftware.swift.model.mx.dic.CreditTransferTransaction34;
import com.prowidesoftware.swift.model.mx.dic.CreditTransferTransaction39;
import com.prowidesoftware.swift.model.mx.dic.FIToFICustomerCreditTransferV08;
import com.prowidesoftware.swift.model.mx.dic.FIToFIPaymentStatusReportV10;
import com.prowidesoftware.swift.model.mx.dic.GroupHeader91;
import com.prowidesoftware.swift.model.mx.dic.GroupHeader93;
import com.prowidesoftware.swift.model.mx.dic.PartyIdentification135;
import com.prowidesoftware.swift.model.mx.dic.PaymentIdentification7;
import com.prowidesoftware.swift.model.mx.dic.PaymentInstruction30;
import com.prowidesoftware.swift.model.mx.dic.PaymentTransaction110;

/**
 * 
 */
@Service
public class Iso20022MessageService {

	public PaymentRequest parsePain001(String xml) {
		MxPain00100109 pain001 = MxPain00100109.parse(xml);
		
		if(pain001 == null || pain001.getCstmrCdtTrfInitn() == null) {
			throw new IllegalArgumentException("Invalid pain.001.001.09 XML payload");
		}
		
		PaymentInstruction30 pmtInf = pain001.getCstmrCdtTrfInitn().getPmtInf().getFirst();
		CreditTransferTransaction34 tx = pmtInf.getCdtTrfTxInf().getFirst();
		
		String endToEndId = tx.getPmtId().getEndToEndId();
		String debtorIban = pmtInf.getDbtrAcct().getId().getIBAN();
		String creditorIban = tx.getCdtrAcct().getId().getIBAN();
		BigDecimal amount = tx.getAmt().getInstdAmt().getValue();
		String currency = tx.getAmt().getInstdAmt().getCcy();
		
		return new PaymentRequest(endToEndId, debtorIban, creditorIban, amount, currency);
	}
	
	public String buildPacs008(PaymentEntity payment) {
		MxPacs00800108 mx = new MxPacs00800108();
		FIToFICustomerCreditTransferV08 doc = new FIToFICustomerCreditTransferV08();
		
		GroupHeader93 grpHdr = new GroupHeader93();
		grpHdr.setMsgId("MSG-" + payment.getPaymentId());
		grpHdr.setCreDtTm(OffsetDateTime.now());
		grpHdr.setNbOfTxs("1");
		doc.setGrpHdr(grpHdr);
		
		CreditTransferTransaction39 tx = new CreditTransferTransaction39();
        PaymentIdentification7 pmtId = new PaymentIdentification7();
        pmtId.setEndToEndId(payment.getEndToEndId());
        pmtId.setTxId(payment.getPaymentId());
        tx.setPmtId(pmtId);

        ActiveCurrencyAndAmount amt = new ActiveCurrencyAndAmount();
        amt.setValue(payment.getInstructedAmount());
        amt.setCcy(payment.getCurrency());
        tx.setIntrBkSttlmAmt(amt);
        tx.setIntrBkSttlmDt(LocalDate.now());

        PartyIdentification135 dbtr = new PartyIdentification135();
        dbtr.setNm("Debtor Client");
        tx.setDbtr(dbtr);

        CashAccount38 dbtrAcct = new CashAccount38();
        AccountIdentification4Choice dbtrId = new AccountIdentification4Choice();
        dbtrId.setIBAN(payment.getDebtorIban());
        dbtrAcct.setId(dbtrId);
        tx.setDbtrAcct(dbtrAcct);

        PartyIdentification135 cdtr = new PartyIdentification135();
        cdtr.setNm("Creditor Client");
        tx.setCdtr(cdtr);

        CashAccount38 cdtrAcct = new CashAccount38();
        AccountIdentification4Choice cdtrId = new AccountIdentification4Choice();
        cdtrId.setIBAN(payment.getCreditorIban());
        cdtrAcct.setId(cdtrId);
        tx.setCdtrAcct(cdtrAcct);

        doc.getCdtTrfTxInf().add(tx);
        mx.setFIToFICstmrCdtTrf(doc);
        return mx.message();
	}
	
	public String buildPacs002(String paymentId, String endToEndId, String statusCode) {
        MxPacs00200110 mx = new MxPacs00200110();
        FIToFIPaymentStatusReportV10 report = new FIToFIPaymentStatusReportV10();

        GroupHeader91 grpHdr = new GroupHeader91();
        grpHdr.setMsgId("STS-" + paymentId);
        grpHdr.setCreDtTm(OffsetDateTime.now());
        report.setGrpHdr(grpHdr);

        PaymentTransaction110 txStatus = new PaymentTransaction110();
        txStatus.setOrgnlEndToEndId(endToEndId);
        txStatus.setOrgnlTxId(paymentId);
        txStatus.setTxSts(statusCode); // ACSC = Settled, RJCT = Rejected

        report.getTxInfAndSts().add(txStatus);
        mx.setFIToFIPmtStsRpt(report);
        return mx.message();
    }

}
